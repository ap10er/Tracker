package com.ap10er.tracker.runner;

import com.ap10er.tracker.service.CartTelegramBot;
import com.ap10er.tracker.service.WildberriesCartScanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnExpression("${tracker.runners.enabled:true} and ${wildberries.headless:true}")
public class CartScanRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CartScanRunner.class);

    private final WildberriesCartScanner scanner;
    private final CartTelegramBot telegramBot;
    private final ConfigurableApplicationContext context;

    public CartScanRunner(WildberriesCartScanner scanner,
                          CartTelegramBot telegramBot,
                          ConfigurableApplicationContext context) {
        this.scanner = scanner;
        this.telegramBot = telegramBot;
        this.context = context;
    }

    @Override
    public void run(String... args) {
        log.info("=== Старт сканирования корзины Wildberries ===");
        boolean success = false;
        try {
            scanner.scanAndSave();
            success = telegramBot.sendCartReport();
        } catch (Exception e) {
            log.error("Сканирование или отправка отчёта завершились ошибкой: {}", e.getMessage(), e);
            telegramBot.sendError("Ошибка сканирования корзины Wildberries: " + e.getMessage());
        } finally {
            int exitCode = success ? 0 : 1;
            log.info("Работа завершена, закрываем приложение (exitCode={})", exitCode);
            SpringApplication.exit(context, () -> exitCode);
        }
    }
}
