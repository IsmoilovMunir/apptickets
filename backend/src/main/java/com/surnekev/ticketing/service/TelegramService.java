package com.surnekev.ticketing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TelegramLog;
import com.surnekev.ticketing.repository.TelegramLogRepository;
import com.surnekev.ticketing.util.OrderNumbers;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramService {

    private final TelegramLogRepository telegramLogRepository;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${telegram.bot-token:}")
    private String botToken;

    @Value("${telegram.manager-chat-id:}")
    private String managerChatId;

    @Value("${telegram.enabled:true}")
    private boolean telegramEnabled;

    @Value("${telegram.bot-username:appticketbot}")
    private String botUsername;

    private volatile String resolvedBotUsername;

    public void notifyReservationHold(Reservation reservation) {
        if (!isConfigured()) {
            log.debug("Telegram bot token or chat id not configured, skipping notification");
            return;
        }

        String text = buildReservationText("Новая бронь", reservation);
        Object replyMarkup = buildInlineKeyboard(reservation);
        for (String chatId : getChatIdsForConcert(reservation.getConcert())) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            payload.put("parse_mode", "HTML");
            payload.put("reply_markup", replyMarkup);
            sendRequest("sendMessage", payload, reservation.getId(), TelegramLog.Direction.OUTBOUND);
        }
    }

    public void notifyPaymentReceipt(Reservation reservation) {
        if (!isConfigured()) {
            return;
        }
        String text = buildReservationText("Чек по заказу загружен", reservation)
                + receiptHint(reservation)
                + "\nОткройте заказ в кабинете, сверьте перевод в банке и подтвердите оплату.";
        for (String chatId : getChatIdsForConcert(reservation.getConcert())) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            payload.put("parse_mode", "HTML");
            sendRequest("sendMessage", payload, reservation.getId(), TelegramLog.Direction.OUTBOUND);
        }
    }

    public void notifyReservationStatus(Reservation reservation) {
        if (!isConfigured()) {
            return;
        }

        String statusText = translateStatus(reservation.getStatus());
        String text = buildReservationText("Статус обновлён: " + statusText, reservation);
        for (String chatId : getChatIdsForConcert(reservation.getConcert())) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            payload.put("parse_mode", "HTML");
            sendRequest("sendMessage", payload, reservation.getId(), TelegramLog.Direction.OUTBOUND);
        }
    }

    /**
     * Возвращает все chat_id для уведомлений: глобальный + привязанные к концерту.
     */
    private Set<String> getChatIdsForConcert(com.surnekev.ticketing.domain.Concert concert) {
        Set<String> ids = new HashSet<>();
        if (StringUtils.hasText(managerChatId)) {
            ids.add(managerChatId.trim());
        }
        if (concert != null && StringUtils.hasText(concert.getTelegramManagerChatIds())) {
            Arrays.stream(concert.getTelegramManagerChatIds().split(","))
                    .map(String::trim)
                    .filter(StringUtils::hasText)
                    .forEach(ids::add);
        }
        return ids;
    }

    private void sendRequest(String method,
                             Map<String, Object> payload,
                             java.util.UUID reservationId,
                             TelegramLog.Direction direction) {
        try {
            persistLog(direction, payload);
            ResponseEntity<TelegramMessageResponse> response = restTemplate.postForEntity(
                    apiUrl(method), payload, TelegramMessageResponse.class);
            persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            if (response.getBody() == null || !response.getBody().isOk()) {
                log.warn("Telegram API call failed for reservation {}: {}", reservationId, response);
            }
        } catch (Exception ex) {
            log.error("Failed to send telegram notification for reservation {}", reservationId, ex);
        }
    }

    public void sendTicketQr(Ticket ticket, byte[] qrBytes) {
        if (!isConfigured()) {
            return;
        }
        Set<String> chatIds = getChatIdsForConcert(
                ticket.getReservation() != null ? ticket.getReservation().getConcert() : null);
        for (String chatId : chatIds) {
            try {
                MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
                body.add("chat_id", chatId);
                body.add("caption", "Билет подтверждён: " + ticket.getId());
                body.add("photo", new ByteArrayResource(qrBytes) {
                    @Override
                    public String getFilename() {
                        return "ticket-" + ticket.getId() + ".png";
                    }
                });
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.MULTIPART_FORM_DATA);
                persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                        "method", "sendPhoto",
                        "ticketId", ticket.getId()
                ));
                ResponseEntity<String> response = restTemplate.postForEntity(
                        apiUrl("sendPhoto"), new HttpEntity<>(body, headers), String.class);
                persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            } catch (Exception ex) {
                log.error("Failed to send ticket QR {} to chat {}", ticket.getId(), chatId, ex);
            }
        }
    }

    public void sendTicketPdf(Ticket ticket, byte[] pdfBytes) {
        if (!isConfigured()) {
            return;
        }
        Set<String> chatIds = getChatIdsForConcert(
                ticket.getReservation() != null ? ticket.getReservation().getConcert() : null);
        for (String chatId : chatIds) {
            try {
                MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
                body.add("chat_id", chatId);
                body.add("caption", "PDF билет: " + ticket.getId());
                body.add("document", new ByteArrayResource(pdfBytes) {
                    @Override
                    public String getFilename() {
                        return "ticket-" + ticket.getId() + ".pdf";
                    }
                });
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.MULTIPART_FORM_DATA);
                persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                        "method", "sendDocument",
                        "ticketId", ticket.getId()
                ));
                ResponseEntity<String> response = restTemplate.postForEntity(
                        apiUrl("sendDocument"), new HttpEntity<>(body, headers), String.class);
                persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            } catch (Exception ex) {
                log.error("Failed to send ticket PDF {} to chat {}", ticket.getId(), chatId, ex);
            }
        }
    }

    private String apiUrl(String method) {
        return "https://api.telegram.org/bot" + botToken + "/" + method;
    }

    private Object buildInlineKeyboard(Reservation reservation) {
        Map<String, Object> confirm = new HashMap<>();
        confirm.put("text", "Проверить оплату");
        confirm.put("callback_data", "confirm:" + reservation.getId());

        Map<String, Object> cancel = new HashMap<>();
        cancel.put("text", "Отменить");
        cancel.put("callback_data", "cancel:" + reservation.getId());

        return Map.of("inline_keyboard", List.of(List.of(confirm, cancel)));
    }

    private String buildReservationText(String prefix, Reservation reservation) {
        boolean simpleMode = reservation.getConcert() != null && reservation.getConcert().isSimpleMode();
        String seats = reservation.getSeats().stream()
                .sorted(Comparator.comparingInt(Seat::getTableNumber).thenComparingInt(Seat::getChairNumber))
                .map(seat -> {
                    boolean numbered = seat.getTableNumber() > 0
                            || (reservation.getConcert() != null && !reservation.getConcert().isSimpleMode());
                    if (!numbered && simpleMode && seat.getCategory() != null) {
                        return seat.getCategory().getName();
                    }
                    if (reservation.getConcert() != null && reservation.getConcert().isTableSeating()) {
                        return "Стол " + seat.getTableNumber();
                    }
                    if (seat.getZoneName() != null && !seat.getZoneName().isBlank()) {
                        return seat.getZoneName() + ", ряд "
                                + (seat.getDisplayRowNumber() == null ? seat.getTableNumber() : seat.getDisplayRowNumber())
                                + ", место " + seat.getChairNumber();
                    }
                    if (seat.getDisplayRowNumber() != null && seat.getTableNumber() > 0) {
                        return "Ряд " + seat.getDisplayRowNumber() + ", место " + seat.getChairNumber();
                    }
                    return "Стол " + seat.getTableNumber() + ", место " + seat.getChairNumber();
                })
                .collect(Collectors.joining("\n"));
        
        // Рассчитываем итоговую цену
        int totalPriceCents = reservation.getSeats().stream()
                .mapToInt(seat -> {
                    if (seat.getPriceOverrideCents() != null) {
                        return seat.getPriceOverrideCents();
                    } else {
                        return seat.getCategory() != null ? seat.getCategory().getPriceCents() : 0;
                    }
                })
                .sum();
        
        String totalPriceFormatted = formatPrice(totalPriceCents);
        boolean tableSeating = reservation.getConcert() != null && reservation.getConcert().isTableSeating();
        String placesLabel = simpleMode && !tableSeating ? "Билеты:" : "Места:";
        
        return """
                <b>%s</b>
                Номер заказа: %s
                Клиент: %s (%s)

                %s
                %s

                Итоговая цена: <b>%s</b>
                Истекает: %s
                """.formatted(prefix,
                OrderNumbers.of(reservation.getId()),
                defaultString(reservation.getBuyerName(), "—"),
                defaultString(reservation.getBuyerPhone(), "—"),
                placesLabel,
                seats,
                totalPriceFormatted,
                reservation.getExpiresAt());
    }

    private String receiptHint(Reservation reservation) {
        String note = reservation.getPaymentReceiptCheckNote();
        if (note == null || note.isBlank()) {
            return "";
        }
        return "\nПодсказка по чеку: " + escapeHtml(note) + "\nЭто автоматическая проверка файла, оплату подтверждайте после поступления перевода в банке.";
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public void sendVerificationCode(String username, String verificationCode) {
        if (!isConfigured() || !StringUtils.hasText(managerChatId)) {
            log.warn("Telegram bot or manager chat id not configured, cannot send verification code");
            return;
        }

        String message = String.format("""
                🔐 <b>Запрос на регистрацию нового менеджера</b>
                
                Имя пользователя: <code>%s</code>
                Код подтверждения: <code>%s</code>
                
                Код действителен 10 минут.
                """, username, verificationCode);

        Map<String, Object> payload = new HashMap<>();
        payload.put("chat_id", managerChatId);
        payload.put("text", message);
        payload.put("parse_mode", "HTML");

        try {
            persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                    "method", "sendMessage",
                    "type", "verification_code",
                    "username", username
            ));
            ResponseEntity<TelegramMessageResponse> response = restTemplate.postForEntity(
                    apiUrl("sendMessage"), payload, TelegramMessageResponse.class);
            persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            if (response.getBody() == null || !response.getBody().isOk()) {
                log.warn("Failed to send verification code to Telegram: {}", response);
            }
        } catch (Exception ex) {
            log.error("Failed to send verification code to Telegram", ex);
            throw new RuntimeException("Не удалось отправить код подтверждения в Telegram", ex);
        }
    }

    public void sendAdminCredentials(String username, String password) {
        if (!isConfigured() || !StringUtils.hasText(managerChatId)) {
            log.warn("Telegram bot or manager chat id not configured, cannot send admin credentials");
            return;
        }

        String message = String.format("""
                🔑 <b>Создан администратор системы</b>
                
                Имя пользователя: <code>%s</code>
                Пароль: <code>%s</code>
                
                ⚠️ <b>ВАЖНО:</b> Обязательно измените пароль после первого входа!
                """, username, password);

        Map<String, Object> payload = new HashMap<>();
        payload.put("chat_id", managerChatId);
        payload.put("text", message);
        payload.put("parse_mode", "HTML");

        try {
            persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                    "method", "sendMessage",
                    "type", "admin_credentials",
                    "username", username
            ));
            ResponseEntity<TelegramMessageResponse> response = restTemplate.postForEntity(
                    apiUrl("sendMessage"), payload, TelegramMessageResponse.class);
            persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            if (response.getBody() == null || !response.getBody().isOk()) {
                log.warn("Failed to send admin credentials to Telegram: {}", response);
            } else {
                log.info("Admin credentials sent to Telegram successfully");
            }
        } catch (HttpClientErrorException ex) {
            String msg = ex.getResponseBodyAsString();
            if (msg != null && msg.contains("chat not found")) {
                log.warn("Telegram: chat not found (TELEGRAM_CHAT_ID={}). Напишите боту /start и укажите полученный Chat ID в настройках.", managerChatId);
            } else {
                log.error("Failed to send admin credentials to Telegram: {}", msg != null ? msg : ex.getMessage());
            }
        } catch (Exception ex) {
            log.error("Failed to send admin credentials to Telegram", ex);
        }
    }

    public void sendPartnerRequest(String fullName, String company, String phone, String email) {
        if (!isConfigured() || !StringUtils.hasText(managerChatId)) {
            log.warn("Telegram bot or manager chat id not configured, cannot send partner request");
            return;
        }

        String message = String.format("""
                🤝 <b>Новая заявка на партнёрство</b>
                
                <b>ФИО:</b> %s
                <b>Компания:</b> %s
                <b>Телефон:</b> <code>%s</code>
                <b>Email:</b> <code>%s</code>
                
                📅 <i>Время заявки: %s</i>
                """, 
                fullName, 
                company, 
                phone, 
                email,
                java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));

        Map<String, Object> payload = new HashMap<>();
        payload.put("chat_id", managerChatId);
        payload.put("text", message);
        payload.put("parse_mode", "HTML");

        try {
            persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                    "method", "sendMessage",
                    "type", "partner_request",
                    "company", company,
                    "fullName", fullName
            ));
            ResponseEntity<TelegramMessageResponse> response = restTemplate.postForEntity(
                    apiUrl("sendMessage"), payload, TelegramMessageResponse.class);
            persistLog(TelegramLog.Direction.INBOUND, response.getBody());
            if (response.getBody() == null || !response.getBody().isOk()) {
                log.warn("Failed to send partner request to Telegram: {}", response);
                throw new RuntimeException("Не удалось отправить заявку в Telegram");
            }
        } catch (Exception ex) {
            log.error("Failed to send partner request to Telegram", ex);
            throw new RuntimeException("Не удалось отправить заявку в Telegram", ex);
        }
    }

    /**
     * Подтверждает получение callback_query (убирает индикатор загрузки на кнопке).
     */
    public void answerCallbackQuery(String callbackQueryId) {
        answerCallbackQuery(callbackQueryId, null);
    }

    public void answerCallbackQuery(String callbackQueryId, String text) {
        if (!isConfigured() || !StringUtils.hasText(callbackQueryId)) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("callback_query_id", callbackQueryId);
            if (StringUtils.hasText(text)) {
                payload.put("text", text);
                payload.put("show_alert", true);
            }
            restTemplate.postForEntity(apiUrl("answerCallbackQuery"), payload, String.class);
        } catch (Exception ex) {
            log.debug("Failed to answer callback query {}", callbackQueryId, ex);
        }
    }

    /**
     * Отправляет сообщение в указанный чат (для ответа на команды бота).
     */
    public boolean sendLoginCode(String chatId, String code) {
        if (!isConfigured() || !StringUtils.hasText(chatId) || !StringUtils.hasText(code)) {
            return false;
        }
        String text = """
                🔐 <b>Код входа в кабинет</b>

                Код: <code>%s</code>

                Код действует 5 минут. Если вы не входили в админку, просто проигнорируйте это сообщение.
                """.formatted(code);
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            payload.put("parse_mode", "HTML");
            persistLog(TelegramLog.Direction.OUTBOUND, Map.of(
                    "method", "sendMessage",
                    "type", "admin_login_code"
            ));
            ResponseEntity<String> response = restTemplate.postForEntity(apiUrl("sendMessage"), payload, String.class);
            return response.getStatusCode().is2xxSuccessful();
        } catch (Exception ex) {
            log.error("Failed to send login code to chat {}", chatId, ex);
            return false;
        }
    }

    public String telegramLink(String startPayload) {
        String username = resolveBotUsername();
        if (!StringUtils.hasText(username) || !StringUtils.hasText(startPayload)) {
            return null;
        }
        return "https://t.me/" + username + "?start=" + startPayload;
    }

    public boolean isBotConfigured() {
        return isConfigured();
    }

    public String currentWebhookUrl() {
        if (!isConfigured()) {
            return "";
        }
        try {
            ResponseEntity<JsonNode> response = restTemplate.getForEntity(apiUrl("getWebhookInfo"), JsonNode.class);
            JsonNode url = response.getBody() == null ? null : response.getBody().path("result").path("url");
            return url != null && url.isTextual() ? url.asText() : "";
        } catch (Exception ex) {
            log.warn("Failed to read Telegram webhook info: {}", ex.getMessage());
            return "";
        }
    }

    public JsonNode getUpdates(long offset, int timeoutSeconds) {
        if (!isConfigured()) {
            return objectMapper.createArrayNode();
        }
        String url = apiUrl("getUpdates") + "?timeout=" + timeoutSeconds + (offset > 0 ? "&offset=" + offset : "");
        ResponseEntity<JsonNode> response = restTemplate.getForEntity(url, JsonNode.class);
        JsonNode result = response.getBody() == null ? null : response.getBody().path("result");
        return result == null || result.isMissingNode() ? objectMapper.createArrayNode() : result;
    }

    public String resolveBotUsername() {
        if (StringUtils.hasText(resolvedBotUsername)) {
            return resolvedBotUsername;
        }
        if (isConfigured()) {
            try {
                ResponseEntity<JsonNode> response = restTemplate.getForEntity(apiUrl("getMe"), JsonNode.class);
                JsonNode username = response.getBody() == null ? null : response.getBody().path("result").path("username");
                if (username != null && username.isTextual() && StringUtils.hasText(username.asText())) {
                    resolvedBotUsername = username.asText();
                    return resolvedBotUsername;
                }
            } catch (Exception ex) {
                log.warn("Failed to resolve Telegram bot username: {}", ex.getMessage());
            }
        }
        resolvedBotUsername = botUsername;
        return resolvedBotUsername;
    }

    public void sendMessageToChat(String chatId, String text) {
        if (!isConfigured() || !StringUtils.hasText(chatId)) {
            return;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            payload.put("parse_mode", "HTML");
            persistLog(TelegramLog.Direction.OUTBOUND, payload);
            ResponseEntity<TelegramMessageResponse> response = restTemplate.postForEntity(
                    apiUrl("sendMessage"), payload, TelegramMessageResponse.class);
            persistLog(TelegramLog.Direction.INBOUND, response.getBody());
        } catch (Exception ex) {
            log.error("Failed to send message to chat {}", chatId, ex);
        }
    }

    private boolean isConfigured() {
        return telegramEnabled && StringUtils.hasText(botToken);
    }

    private void persistLog(TelegramLog.Direction direction, Object payload) {
        if (payload == null) {
            return;
        }
        try {
            JsonNode node = objectMapper.valueToTree(payload);
            telegramLogRepository.save(TelegramLog.builder()
                    .direction(direction)
                    .payload(node)
                    .createdAt(Instant.now())
                    .build());
        } catch (Exception ex) {
            log.debug("Unable to persist telegram log", ex);
        }
    }

    private String defaultString(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    private String translateStatus(com.surnekev.ticketing.domain.ReservationStatus status) {
        return switch (status) {
            case HELD -> "Забронировано";
            case PARTIALLY_CONFIRMED -> "Частично подтверждено";
            case PARTIALLY_CANCELLED -> "Частично отменено";
            case CONFIRMED -> "Подтверждено";
            case CANCELLED -> "Отменено";
            case EXPIRED -> "Истекло";
        };
    }

    private String formatPrice(int priceCents) {
        double priceRubles = priceCents / 100.0;
        return String.format("%.2f ₽", priceRubles);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    private static class TelegramMessageResponse {
        private boolean ok;
        private Result result;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        private static class Result {
            private Long message_id;
        }
    }
}

