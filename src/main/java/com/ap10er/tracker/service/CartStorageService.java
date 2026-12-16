package com.ap10er.tracker.service;

import com.ap10er.tracker.model.CartItem;
import com.ap10er.tracker.repository.CartItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Синхронизация отсканированной корзины с БД одной транзакцией
 * (без N+1 запросов на каждый товар).
 */
@Service
public class CartStorageService {

    private static final Logger log = LoggerFactory.getLogger(CartStorageService.class);

    private final CartItemRepository repository;

    public CartStorageService(CartItemRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void syncCart(List<CartItem> scannedItems) {
        Map<String, CartItem> existing = repository.findAll().stream()
                .collect(Collectors.toMap(CartItem::getArticle, Function.identity()));
        Set<String> scannedArticles = new HashSet<>();
        List<CartItem> toSave = new ArrayList<>();

        for (CartItem item : scannedItems) {
            scannedArticles.add(item.getArticle());
            CartItem stored = existing.get(item.getArticle());
            if (stored != null) {
                BigDecimal current = item.getPrice();
                BigDecimal historicalMin = stored.getMinPrice() != null ? stored.getMinPrice() : current;
                BigDecimal newMin = current.min(historicalMin);

                stored.setName(item.getName());
                stored.setPrice(current);
                stored.setMinPrice(newMin);
                toSave.add(stored);
                log.info("Обновлён: {} | {} | текущая={} | минимум={} | новый минимум={}",
                        stored.getName(), stored.getArticle(), current, historicalMin, newMin);
            } else {
                item.setMinPrice(item.getPrice());
                toSave.add(item);
                log.info("Добавлен: {} | {} | текущая={} | минимум={}",
                        item.getName(), item.getArticle(), item.getPrice(), item.getMinPrice());
            }
        }

        repository.saveAll(toSave);

        List<CartItem> stale = existing.values().stream()
                .filter(dbItem -> !scannedArticles.contains(dbItem.getArticle()))
                .toList();
        if (!stale.isEmpty()) {
            repository.deleteAllInBatch(stale);
            for (CartItem removed : stale) {
                log.info("Удалён (нет в корзине): {} | {}", removed.getName(), removed.getArticle());
            }
        }
    }

    @Transactional
    public void clearCart() {
        long count = repository.count();
        repository.deleteAllInBatch();
        log.info("Корзина пуста — удалено записей из БД: {}", count);
    }
}
