package com.surnekev.ticketing.service;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramPollingService {

    private final TelegramService telegramService;
    private final TelegramUpdateHandler telegramUpdateHandler;

    @Value("${telegram.polling:false}")
    private String pollingMode;

    private volatile boolean running;
    private Thread worker;

    @EventListener(ApplicationReadyEvent.class)
    public void startIfNeeded() {
        if (!telegramService.isBotConfigured()) {
            return;
        }
        if ("false".equalsIgnoreCase(pollingMode) || "off".equalsIgnoreCase(pollingMode)) {
            return;
        }
        boolean force = "true".equalsIgnoreCase(pollingMode) || "on".equalsIgnoreCase(pollingMode);
        String webhookUrl = telegramService.currentWebhookUrl();
        if (!force && StringUtils.hasText(webhookUrl)) {
            log.info("Telegram webhook is set, polling is off");
            return;
        }
        running = true;
        worker = new Thread(this::pollLoop, "telegram-polling");
        worker.setDaemon(true);
        worker.start();
        log.info("Telegram polling started because webhook is empty");
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (worker != null) {
            worker.interrupt();
        }
    }

    private void pollLoop() {
        long offset = 0;
        while (running) {
            try {
                JsonNode updates = telegramService.getUpdates(offset, 25);
                if (updates == null || !updates.isArray()) {
                    continue;
                }
                for (JsonNode update : updates) {
                    long updateId = update.path("update_id").asLong();
                    try {
                        telegramUpdateHandler.handle(update);
                    } catch (Exception ex) {
                        log.error("Failed to handle Telegram update {}", updateId, ex);
                    }
                    offset = Math.max(offset, updateId + 1);
                }
            } catch (Exception ex) {
                if (!running) {
                    return;
                }
                log.warn("Telegram polling failed: {}", ex.getMessage());
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
