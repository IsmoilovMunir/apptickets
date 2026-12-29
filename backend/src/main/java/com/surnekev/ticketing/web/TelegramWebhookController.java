package com.surnekev.ticketing.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.surnekev.ticketing.service.TelegramUpdateHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook для Telegram Bot API.
 * Принимает raw Update от Telegram: сообщения (/start, /myid) и callback_query (подтверждение/отмена брони).
 */
@RestController
@RequestMapping("/api/telegram")
@RequiredArgsConstructor
public class TelegramWebhookController {

    private final TelegramUpdateHandler telegramUpdateHandler;

    @PostMapping("/webhook")
    public ResponseEntity<Void> handleWebhook(@RequestBody JsonNode update) {
        if (update == null) {
            return ResponseEntity.badRequest().build();
        }
        telegramUpdateHandler.handle(update);
        return ResponseEntity.ok().build();
    }
}
