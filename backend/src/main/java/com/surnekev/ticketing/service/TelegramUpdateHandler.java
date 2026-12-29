package com.surnekev.ticketing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.surnekev.ticketing.dto.CancelReservationRequest;
import com.surnekev.ticketing.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramUpdateHandler {

    private final ReservationService reservationService;
    private final TelegramService telegramService;
    private final PaymentReviewService paymentReviewService;
    private final ReservationRepository reservationRepository;
    private final AdminLoginService adminLoginService;

    public void handle(JsonNode update) {
        if (update == null) {
            return;
        }
        JsonNode message = update.get("message");
        if (message != null) {
            handleMessage(message);
            return;
        }
        JsonNode callbackQuery = update.get("callback_query");
        if (callbackQuery != null) {
            handleCallbackQuery(callbackQuery);
        }
    }

    private void handleMessage(JsonNode message) {
        JsonNode chat = message.get("chat");
        JsonNode textNode = message.get("text");
        if (chat == null || textNode == null) {
            return;
        }

        String chatId = chat.get("id").asText();
        String text = textNode.asText().trim();
        String startPayload = startPayload(text);

        if (startPayload != null && startPayload.startsWith("link_")) {
            try {
                adminLoginService.bindTelegramByStartPayload(startPayload, chatId);
            } catch (Exception ex) {
                String reply = ex.getMessage() == null || ex.getMessage().isBlank()
                        ? "Не удалось привязать Telegram. Вернитесь на страницу входа и попробуйте снова."
                        : ex.getMessage();
                telegramService.sendMessageToChat(chatId, reply);
            }
            return;
        }

        if ("/start".equalsIgnoreCase(text) || "/myid".equalsIgnoreCase(text) || startPayload != null) {
            String response = """
                    👋 <b>App Ticket Bot</b>

                    Ваш Chat ID: <code>%s</code>

                    Если вы входите в кабинет, откройте бота по кнопке на странице входа и нажмите Start. После привязки код придёт сюда.
                    """.formatted(chatId);
            telegramService.sendMessageToChat(chatId, response);
            log.debug("Sent chat ID {} to user", chatId);
        }
    }

    private String startPayload(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (!trimmed.toLowerCase().startsWith("/start")) {
            return null;
        }
        String rest = trimmed.substring("/start".length()).trim();
        if (rest.startsWith("@")) {
            int space = rest.indexOf(' ');
            rest = space < 0 ? "" : rest.substring(space + 1).trim();
        }
        return rest.isEmpty() ? null : rest;
    }

    private void handleCallbackQuery(JsonNode callbackQuery) {
        JsonNode callbackQueryIdNode = callbackQuery.get("id");
        String callbackQueryId = callbackQueryIdNode == null ? null : callbackQueryIdNode.asText();

        JsonNode dataNode = callbackQuery.get("data");
        if (dataNode == null) {
            telegramService.answerCallbackQuery(callbackQueryId);
            return;
        }

        String data = dataNode.asText();
        String[] parts = data.split(":", 2);
        if (parts.length != 2) {
            log.warn("Invalid callback_data format: {}", data);
            telegramService.answerCallbackQuery(callbackQueryId);
            return;
        }

        String action = parts[0].toLowerCase();
        String reservationIdStr = parts[1].trim();

        try {
            UUID reservationId = UUID.fromString(reservationIdStr);
            if ("confirm".equals(action)) {
                var reservation = reservationRepository.findById(reservationId).orElse(null);
                if (reservation != null && !paymentReviewService.confirmAllowed(reservation)) {
                    telegramService.answerCallbackQuery(callbackQueryId,
                            "Сначала откройте банк и отметьте перевод в кабинете. Скриншот чека оплату не подтверждает.");
                    String chatId = callbackQuery.path("message").path("chat").path("id").asText(null);
                    if (chatId != null && !chatId.isBlank()) {
                        telegramService.sendMessageToChat(chatId,
                                "Заказ ещё нельзя подтвердить из Telegram. Откройте кабинет, найдите входящий перевод в банке и отметьте сверку.");
                    }
                    return;
                }
                reservationService.confirmReservation(reservationId, "telegram");
                telegramService.answerCallbackQuery(callbackQueryId);
            } else if ("cancel".equals(action)) {
                reservationService.cancelReservation(reservationId,
                        new CancelReservationRequest("telegram", "telegram cancel"), false);
                telegramService.answerCallbackQuery(callbackQueryId);
            } else {
                telegramService.answerCallbackQuery(callbackQueryId);
            }
        } catch (Exception ex) {
            log.error("Failed to process callback for reservation {}", reservationIdStr, ex);
            telegramService.answerCallbackQuery(callbackQueryId, "Не удалось обработать заказ");
        }
    }
}
