package com.ap10er.tracker.runner;

import com.ap10er.tracker.config.WildberriesProperties;
import com.ap10er.tracker.service.WildberriesSessionSupport;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.LoadState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@ConditionalOnExpression("${tracker.runners.enabled:true} and !${wildberries.headless:true}")
public class SessionCaptureRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SessionCaptureRunner.class);

    private final WildberriesProperties props;

    public SessionCaptureRunner(WildberriesProperties props) {
        this.props = props;
    }

    @Override
    public void run(String... args) throws Exception {
        Path profileDir = Path.of(props.getUserDataDir()).toAbsolutePath();
        Files.createDirectories(profileDir);

        log.info("=== Режим получения сессии Wildberries ===");
        log.info("Откройте браузер и авторизуйтесь на {}", props.getCartUrl());
        log.info("Профиль браузера: {}", profileDir);
        log.info("Ожидание: до 120 секунд (или нажмите Enter в терминале для сохранения).");

        try (Playwright playwright = Playwright.create()) {
            BrowserType.LaunchPersistentContextOptions options = new BrowserType.LaunchPersistentContextOptions()
                    .setHeadless(false)
                    .setLocale("ru-RU")
                    .setViewportSize(1440, 900);
            try (BrowserContext context = playwright.firefox().launchPersistentContext(profileDir, options)) {
                Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);
                page.navigate(props.getCartUrl());
                page.waitForLoadState(LoadState.DOMCONTENTLOADED);
                log.info("Текущий URL после загрузки: {}", page.url());

                AtomicBoolean enterPressed = new AtomicBoolean(false);
                Thread waiter = new Thread(() -> {
                    try {
                        System.in.read();
                    } catch (Exception ignored) {
                    } finally {
                        enterPressed.set(true);
                    }
                });
                waiter.setDaemon(true);
                waiter.start();
                long deadline = System.currentTimeMillis() + 120_000;
                while (System.currentTimeMillis() < deadline && !enterPressed.get()) {
                    Thread.sleep(500);
                }

                log.info("Текущий URL перед сохранением: {}", page.url());
                String authState = WildberriesSessionSupport.authState(page);
                log.info("Состояние авторизации (_sys_auth): {}", authState);
                if (WildberriesSessionSupport.isUnauthorized(page)) {
                    log.warn("Сессия выглядит неавторизованной (_sys_auth={}). "
                            + "Войдите в аккаунт Wildberries в открытом окне и запустите режим захвата снова.",
                            authState);
                } else {
                    log.info("Сессия авторизована; профиль сохранён в {}", profileDir);
                }
            }
        }
        log.info("=== Завершение режима получения сессии ===");
    }
}
