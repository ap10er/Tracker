package com.ap10er.tracker.service;

import com.ap10er.tracker.config.WildberriesProperties;
import com.ap10er.tracker.model.CartItem;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.LoadState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class WildberriesCartScanner {

    private static final Logger log = LoggerFactory.getLogger(WildberriesCartScanner.class);

    private static final Pattern SKU_FROM_URL = Pattern.compile("/catalog/(\\d{5,})");

    private static final String[] CARD_SELECTORS = {
            "[data-basket-item-id]",
            "[class*='listItemWrap']",
            "[class*='listItemGood']",
            ".basket__item",
            "[class*='basket__item']",
            "[class*='basket-item']",
            "[data-bag-item]",
            "[class*='basketItem']",
            "[class*='cartItem']",
            "[class*='productCard']",
            "[class*='goodsItem']",
            "[class*='itemWrap']",
            "a[href*='/catalog/']"
    };

    private static final String[] EMPTY_CART_MARKERS = {
            "корзина пуста",
            "в корзине пока ничего нет",
            "в корзине пусто",
            "пока нет товаров",
            "добавьте товары в корзину",
            "начните покупать"
    };

    private final WildberriesProperties props;
    private final CartStorageService storageService;

    public WildberriesCartScanner(WildberriesProperties props, CartStorageService storageService) {
        this.props = props;
        this.storageService = storageService;
    }

    public void scanAndSave() throws IOException {
        log.info("Конфигурация Wildberries: cartUrl={}, userDataDir={}, headless={}",
                props.getCartUrl(), props.getUserDataDir(), props.isHeadless());

        if (props.getUserDataDir() == null || props.getUserDataDir().isBlank()) {
            throw new IllegalStateException("Не задан wildberries.user-data-dir в application.properties");
        }
        if (props.getCartUrl() == null || props.getCartUrl().isBlank()) {
            throw new IllegalStateException("Не задан wildberries.cart-url в application.properties");
        }

        Path profileDir = Path.of(props.getUserDataDir()).toAbsolutePath();
        Files.createDirectories(profileDir);

        try (Playwright playwright = Playwright.create()) {
            BrowserType.LaunchPersistentContextOptions options = new BrowserType.LaunchPersistentContextOptions()
                    .setHeadless(props.isHeadless())
                    .setLocale("ru-RU")
                    .setViewportSize(1440, 900);
            try (BrowserContext context = playwright.firefox().launchPersistentContext(profileDir, options)) {
                Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);

                log.info("Открываем корзину Wildberries: {}", props.getCartUrl());
                page.navigate(props.getCartUrl());
                page.waitForLoadState(LoadState.DOMCONTENTLOADED);
                // Wildberries — SPA: карточки корзины рендерятся JS после DOMContentLoaded.
                page.waitForTimeout(8000);
                String actualUrl = page.url();
                String title = page.title();
                log.info("Фактический URL: {}", actualUrl);
                log.info("Заголовок страницы: {}", title);

                if (!actualUrl.contains("/lk/basket") && !actualUrl.contains("basket")) {
                    log.error("Страница корзины не открылась: фактический URL={} (ожидалась корзина). БД не изменена.",
                            actualUrl);
                    throw new IllegalStateException("Wildberries не открыл корзину. БД не изменена.");
                }

                String html = page.content();
                try {
                    Path dump = Path.of("wildberries-cart-dump.html");
                    Files.writeString(dump, html);
                    log.info("HTML корзины сохранён в {}", dump.toAbsolutePath());
                } catch (Exception e) {
                    log.warn("Не удалось сохранить HTML корзины: {}", e.getMessage());
                }

                if (html.contains("captcha-support@rwb.ru")
                        || html.contains("support-countdown-text")
                        || html.contains("/__wbaas/challenges/antibot/")) {
                    throw new IllegalStateException("Wildberries вернул страницу проверки вместо корзины. "
                            + "БД не изменена.");
                }

                String authState = WildberriesSessionSupport.authState(page);
                log.info("Состояние авторизации Wildberries (_sys_auth): {}", authState);
                if ("unauth".equalsIgnoreCase(authState)) {
                    throw new IllegalStateException("Сессия Wildberries не авторизована. Запустите приложение с "
                            + "wildberries.headless=false, войдите в аккаунт и повторите сканирование.");
                }

                List<CartItem> items = parseCart(page);
                log.info("Найдено товаров в корзине Wildberries: {}", items.size());

                if (items.isEmpty()) {
                    if (isEmptyCart(page)) {
                        log.info("Корзина Wildberries пуста — очищаем таблицу cart_items.");
                        storageService.clearCart();
                        return;
                    }
                    log.error("Карточки товаров не найдены — сканирование считается неудачным, "
                            + "БД не изменена. Проверьте сессию и wildberries-cart-dump.html.");
                    throw new IllegalStateException("Не удалось прочитать товары корзины. БД не изменена.");
                }

                storageService.syncCart(items);
                log.info("Сканирование завершено, обработано товаров: {}", items.size());
            }
        }
    }

    private boolean isEmptyCart(Page page) {
        try {
            if (page.querySelector("[class*='emptyBasket'], [class*='emptyCart'], "
                    + "[class*='basketEmpty'], [class*='empty-basket']") != null) {
                return true;
            }
            String text = page.innerText("body").toLowerCase(Locale.ROOT);
            for (String marker : EMPTY_CART_MARKERS) {
                if (text.contains(marker)) {
                    return true;
                }
            }
        } catch (Exception e) {
            log.warn("Не удалось проверить пустоту корзины: {}", e.getMessage());
        }
        return false;
    }

    private List<CartItem> parseCart(Page page) {
        List<CartItem> result = new ArrayList<>();

        List<ElementHandle> cards = List.of();
        for (String selector : CARD_SELECTORS) {
            List<ElementHandle> found = page.querySelectorAll(selector);
            log.info("Селектор {}: найдено {}", selector, found.size());
            if (!found.isEmpty()) {
                cards = found;
                log.info("Используем селектор карточек: {} (найдено {})", selector, found.size());
                break;
            }
        }

        if (cards.isEmpty()) {
            log.warn("Карточки товаров не найдены.");
            return result;
        }

        for (ElementHandle card : cards) {
            try {
                ElementHandle link = card.querySelector("a[href*='/catalog/']");
                String href = link == null ? null : link.getAttribute("href");
                String article = extractArticle(href, card);
                if (article == null) {
                    continue;
                }

                String name = extractName(card, link);
                BigDecimal price = extractPrice(card);
                if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                    log.warn("Не удалось определить цену товара {} — позиция пропущена", article);
                    continue;
                }
                result.add(new CartItem(name, article, price));
            } catch (Exception e) {
                log.warn("Ошибка разбора карточки товара: {}", e.getMessage());
            }
        }
        return result;
    }

    private String extractArticle(String href, ElementHandle card) {
        if (href != null) {
            Matcher m = SKU_FROM_URL.matcher(href);
            if (m.find()) {
                return m.group(1);
            }
        }
        for (String attr : new String[]{"data-basket-item-id", "data-product-id", "data-sku", "data-id"}) {
            String v = card.getAttribute(attr);
            if (v != null && v.matches("\\d{5,}")) {
                return v;
            }
        }
        return null;
    }

    private String extractName(ElementHandle card, ElementHandle link) {
        String[] nameSelectors = {
                "[class*='goodInfoName']",
                "[class*='goodInfoTitle']",
                "a[href*='/catalog/']"
        };
        for (String sel : nameSelectors) {
            ElementHandle el = card.querySelector(sel);
            if (el != null) {
                String text = el.innerText();
                if (text != null && !text.isBlank()) {
                    return text.trim();
                }
            }
        }
        if (link != null) {
            String alt = link.getAttribute("title");
            if (alt != null && !alt.isBlank()) {
                return alt.trim();
            }
        }
        String imgAlt = card.getAttribute("alt");
        return imgAlt != null && !imgAlt.isBlank() ? imgAlt.trim() : "(без названия)";
    }

    private BigDecimal extractPrice(ElementHandle card) {
        ElementHandle priceEl = card.querySelector("[class*='listItemPriceWithoutWallet']");
        BigDecimal parsed = PriceParser.parse(firstTextNode(priceEl));
        if (parsed != null) {
            return parsed;
        }

        String[] priceSelectors = {
                "[class*='listItemPrice']:not([class*='priceOld'])",
                "[class*='finalPrice']",
                "[class*='wrapPrice']"
        };
        for (String sel : priceSelectors) {
            ElementHandle el = card.querySelector(sel);
            if (el == null) {
                continue;
            }
            String candidate = firstTextNode(el);
            if (candidate.isBlank() || candidate.contains("Нет в наличии")) {
                continue;
            }
            parsed = PriceParser.parse(candidate);
            if (parsed != null) {
                return parsed;
            }
        }
        return null;
    }

    private String firstTextNode(ElementHandle el) {
        if (el == null) {
            return "";
        }
        Object value = el.evaluate(
                "node => { " +
                        "  const target = node.querySelector('span') || node; " +
                        "  for (const n of target.childNodes) { " +
                        "    if (n.nodeType === Node.TEXT_NODE) return (n.textContent || '').trim(); " +
                        "  } " +
                        "  return ''; " +
                        "}"
        );
        return value == null ? "" : value.toString().trim();
    }
}
