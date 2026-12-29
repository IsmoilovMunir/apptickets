package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.lang.NonNull;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private static final ZoneId MOSCOW_ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(MOSCOW_ZONE);

    private final JavaMailSender mailSender;
    private final ExecutorService mailExecutor = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "ticket-mail");
        thread.setDaemon(true);
        return thread;
    });

    @Value("${mail.from:no-reply@apptickit.ru}")
    private String fromAddress;

    @Value("${mail.enabled:true}")
    private boolean mailEnabled;

    public void sendTickets(Reservation reservation, List<TicketAttachment> attachments, List<Ticket> confirmedTickets) {
        if (attachments == null || attachments.isEmpty()) {
            return;
        }
        String buyerEmail = reservation.getBuyerEmail();
        if (!StringUtils.hasText(buyerEmail)) {
            log.debug("Reservation {} does not have email, skipping ticket sending", reservation.getId());
            return;
        }
        if (!isConfigured()) {
            log.debug("Mail sender host is not configured, skipping email delivery");
            return;
        }
        String from = StringUtils.hasText(fromAddress) ? fromAddress : "no-reply@apptickit.ru";
        String subject = "Ваши билеты на " + safe(reservation.getConcert().getTitle());
        String body = buildBody(reservation, confirmedTickets);
        List<TicketAttachment> files = List.copyOf(attachments);
        var reservationId = reservation.getId();
        mailExecutor.execute(() -> deliver(reservationId, from, buyerEmail, subject, body, files));
    }

    private void deliver(Object reservationId, String from, String buyerEmail, String subject, String body, List<TicketAttachment> attachments) {
        try {
            applyMailTimeouts();
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(Objects.requireNonNull(from));
            helper.setTo(Objects.requireNonNull(buyerEmail));
            helper.setSubject(Objects.requireNonNull(subject));
            helper.setText(body, false);
            for (TicketAttachment attachment : attachments) {
                helper.addAttachment(
                        attachment.fileName(),
                        new ByteArrayResource(attachment.data()),
                        "application/pdf");
            }
            mailSender.send(mimeMessage);
            log.info("Tickets emailed to {} for reservation {}", buyerEmail, reservationId);
        } catch (Exception ex) {
            log.error("Failed to send tickets for reservation {}", reservationId, ex);
        }
    }

    private void applyMailTimeouts() {
        if (mailSender instanceof JavaMailSenderImpl impl) {
            impl.getJavaMailProperties().put("mail.smtp.connectiontimeout", "10000");
            impl.getJavaMailProperties().put("mail.smtp.timeout", "10000");
            impl.getJavaMailProperties().put("mail.smtp.writetimeout", "10000");
        }
    }

    public boolean isConfigured() {
        if (!mailEnabled) {
            return false;
        }
        if (mailSender instanceof JavaMailSenderImpl impl) {
            return StringUtils.hasText(impl.getHost());
        }
        return true;
    }

    public boolean sendBuyerMail(String recipient, String subject, String body) {
        if (!StringUtils.hasText(recipient) || !isConfigured()) {
            return false;
        }
        String from = StringUtils.hasText(fromAddress) ? fromAddress : "no-reply@apptickit.ru";
        try {
            applyMailTimeouts();
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, StandardCharsets.UTF_8.name());
            helper.setFrom(Objects.requireNonNull(from));
            helper.setTo(Objects.requireNonNull(recipient));
            helper.setSubject(Objects.requireNonNull(subject));
            helper.setText(body, false);
            mailSender.send(mimeMessage);
            log.info("Buyer mailing sent to {}", recipient);
            return true;
        } catch (Exception ex) {
            log.error("Failed to send buyer mailing to {}", recipient, ex);
            return false;
        }
    }

    private String buildBody(Reservation reservation, List<Ticket> confirmedTickets) {
        String concertTitle = safe(reservation.getConcert().getTitle());
        var sessionStart = reservation.getSession() != null
                ? reservation.getSession().getStartsAt()
                : reservation.getConcert().getConcertDate();
        String dateTime = sessionStart != null
                ? DATE_TIME_FORMATTER.format(sessionStart)
                : "Уточняется";
        boolean simpleMode = reservation.getConcert() != null && reservation.getConcert().isSimpleMode();
        boolean tableSeating = reservation.getConcert() != null && reservation.getConcert().isTableSeating();
        StringBuilder seats = new StringBuilder();
        if (confirmedTickets != null && !confirmedTickets.isEmpty()) {
            confirmedTickets.forEach(ticket -> appendSeatLine(seats, ticket.getSeat(), simpleMode, tableSeating));
        } else {
            reservation.getSeats().forEach(seat -> appendSeatLine(seats, seat, simpleMode, tableSeating));
        }

        String placesLabel = simpleMode && !tableSeating ? "Забронированные билеты:" : "Забронированные места:";
        return """
                Здравствуйте, %s!

                Ваши билеты на концерт "%s" подтверждены.
                Дата и время: %s
                Место проведения: %s

                %s
                %s

                Во вложении находятся файлы в формате PDF. Покажите билет на входе или распечатайте заранее.

                С уважением,
                команда App Tickit
                """.formatted(
                safe(reservation.getBuyerName()),
                concertTitle,
                dateTime,
                safe(reservation.getConcert().getVenue()),
                placesLabel,
                seats.toString().isBlank() ? "—" + System.lineSeparator() : seats);
    }

    private void appendSeatLine(StringBuilder builder, Seat seat, boolean simpleMode, boolean tableSeating) {
        if (seat == null) {
            return;
        }
        boolean numberedSeat = seat.getTableNumber() > 0 || !simpleMode;
        if (!numberedSeat && seat.getCategory() != null) {
            builder.append("- ")
                    .append(seat.getCategory().getName())
                    .append(System.lineSeparator());
        } else if (tableSeating) {
            builder.append("- Стол ")
                    .append(seat.getTableNumber())
                    .append(System.lineSeparator());
        } else if (seat.getZoneName() != null && !seat.getZoneName().isBlank()) {
            builder.append("- ").append(seat.getZoneName())
                    .append(", ряд ")
                    .append(seat.getDisplayRowNumber() == null ? seat.getTableNumber() : seat.getDisplayRowNumber())
                    .append(", место ")
                    .append(seat.getChairNumber())
                    .append(System.lineSeparator());
        } else if (seat.getDisplayRowNumber() != null && seat.getTableNumber() > 0) {
            builder.append("- Ряд ")
                    .append(seat.getDisplayRowNumber())
                    .append(", место ")
                    .append(seat.getChairNumber())
                    .append(System.lineSeparator());
        } else {
            builder.append("- Стол ")
                    .append(seat.getTableNumber())
                    .append(", место ")
                    .append(seat.getChairNumber())
                    .append(System.lineSeparator());
        }
    }

    public void sendRefundNotification(Reservation reservation, List<Ticket> refundedTickets, String reason) {
        String buyerEmail = reservation.getBuyerEmail();
        if (!StringUtils.hasText(buyerEmail)) {
            log.debug("Reservation {} does not have email, skipping refund notification", reservation.getId());
            return;
        }
        if (!isConfigured()) {
            log.debug("Mail sender host is not configured, skipping email delivery");
            return;
        }
        String from = StringUtils.hasText(fromAddress) ? fromAddress : "no-reply@apptickit.ru";
        String subject = "Возврат билетов на " + safe(reservation.getConcert().getTitle());
        String body = buildRefundBody(reservation, refundedTickets, reason);
        var reservationId = reservation.getId();
        mailExecutor.execute(() -> {
            try {
                applyMailTimeouts();
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, StandardCharsets.UTF_8.name());
                helper.setFrom(Objects.requireNonNull(from));
                helper.setTo(Objects.requireNonNull(buyerEmail));
                helper.setSubject(Objects.requireNonNull(subject));
                helper.setText(body, false);
                mailSender.send(mimeMessage);
                log.info("Refund notification sent to {} for reservation {}", buyerEmail, reservationId);
            } catch (Exception ex) {
                log.error("Failed to send refund notification for reservation {}", reservationId, ex);
            }
        });
    }

    private String buildRefundBody(Reservation reservation, List<Ticket> refundedTickets, String reason) {
        String concertTitle = safe(reservation.getConcert().getTitle());
        var sessionStart = reservation.getSession() != null
                ? reservation.getSession().getStartsAt()
                : reservation.getConcert().getConcertDate();
        String dateTime = sessionStart != null
                ? DATE_TIME_FORMATTER.format(sessionStart)
                : "Уточняется";
        boolean simpleMode = reservation.getConcert() != null && reservation.getConcert().isSimpleMode();
        boolean tableSeating = reservation.getConcert() != null && reservation.getConcert().isTableSeating();
        StringBuilder seats = new StringBuilder();
        if (refundedTickets != null && !refundedTickets.isEmpty()) {
            refundedTickets.forEach(ticket -> appendSeatLine(seats, ticket.getSeat(), simpleMode, tableSeating));
        }

        String reasonText = StringUtils.hasText(reason) ? reason : "Возврат по запросу";
        String refundLabel = simpleMode && !tableSeating ? "Возвращённые билеты:" : "Возвращённые места:";

        return """
                Здравствуйте, %s!

                Уведомляем вас о возврате ваших билетов на концерт "%s".
                Дата и время концерта: %s
                Место проведения: %s

                %s
                %s

                Причина возврата: %s

                Средства будут возвращены в соответствии с политикой возврата.

                Если у вас возникли вопросы, пожалуйста, свяжитесь с нами.

                С уважением,
                команда App Tickit
                """.formatted(
                safe(reservation.getBuyerName()),
                concertTitle,
                dateTime,
                safe(reservation.getConcert().getVenue()),
                refundLabel,
                seats.toString().isBlank() ? "—" + System.lineSeparator() : seats,
                reasonText);
    }

    @Value("${scheme-request.email:${mail.from:info@appticket.ru}}")
    private String schemeRequestEmail;

    @Value("${app.public-url:}")
    private String publicUrl;

    public record MailAttachment(@NonNull String fileName, @NonNull byte[] data, String contentType) {
    }

    public void sendSchemeRequestToAdmin(Long requestId, String organizerName, String organizerPhone,
                                         String organizerEmail, String contactEmail, String title,
                                         String comment, String concertTitle, List<MailAttachment> attachments) {
        String recipient = StringUtils.hasText(schemeRequestEmail) ? schemeRequestEmail : fromAddress;
        if (!StringUtils.hasText(recipient)) {
            log.warn("Адрес для заявок на схемы не задан, письмо по заявке {} не отправлено", requestId);
            return;
        }
        String link = absoluteLink("/admin/scheme-requests?request=" + requestId);
        StringBuilder body = new StringBuilder();
        body.append("Новая заявка на схему зала №").append(requestId).append(".\n\n");
        body.append("Организатор: ").append(safe(organizerName)).append('\n');
        body.append("Телефон организатора: ").append(safe(organizerPhone)).append('\n');
        body.append("Почта организатора: ").append(safe(organizerEmail)).append('\n');
        body.append("Контактная почта для ответа: ").append(safe(contactEmail)).append('\n');
        body.append("Название площадки или схемы: ").append(safe(title)).append('\n');
        if (StringUtils.hasText(concertTitle)) {
            body.append("Мероприятие: ").append(concertTitle).append('\n');
        }
        body.append("\nКомментарий:\n").append(StringUtils.hasText(comment) ? comment : "—").append("\n\n");
        body.append("Заявка в админке: ").append(link).append('\n');
        if (attachments != null && !attachments.isEmpty()) {
            body.append("Вложения: ").append(attachments.size()).append('\n');
        }
        sendNotification("scheme-request-" + requestId, recipient,
                "Новая заявка на схему: " + safe(title), body.toString(),
                attachments == null ? List.of() : attachments);
    }

    public void sendSchemeRequestDone(Long requestId, String recipient, String title, String schemeName) {
        if (!StringUtils.hasText(recipient)) {
            return;
        }
        String body = """
                Здравствуйте!

                Схема по вашей заявке «%s» готова.
                Название схемы в библиотеке: %s

                Выберите её в каталоге схем при добавлении мероприятия:
                %s

                С уважением,
                команда App Tickit
                """.formatted(safe(title), safe(schemeName), absoluteLink("/admin/schemes"));
        sendNotification("scheme-request-" + requestId, recipient,
                "Схема по заявке «" + safe(title) + "» готова", body, List.of());
    }

    public void sendSchemeRequestRejected(Long requestId, String recipient, String title, String adminComment) {
        if (!StringUtils.hasText(recipient)) {
            return;
        }
        String body = """
                Здравствуйте!

                Заявка на схему «%s» отклонена.

                Комментарий администратора:
                %s

                С уважением,
                команда App Tickit
                """.formatted(safe(title), StringUtils.hasText(adminComment) ? adminComment : "—");
        sendNotification("scheme-request-" + requestId, recipient,
                "Заявка на схему «" + safe(title) + "» отклонена", body, List.of());
    }

    private String absoluteLink(String path) {
        if (!StringUtils.hasText(publicUrl)) {
            return path;
        }
        String base = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
        return base + path;
    }

    private void sendNotification(String reference, String recipient, String subject, String body,
                                  List<MailAttachment> attachments) {
        if (!isConfigured()) {
            log.warn("Почтовый сервер не настроен, уведомление {} для {} не отправлено", reference, recipient);
            return;
        }
        String from = StringUtils.hasText(fromAddress) ? fromAddress : "no-reply@apptickit.ru";
        List<MailAttachment> files = List.copyOf(attachments);
        mailExecutor.execute(() -> {
            try {
                applyMailTimeouts();
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, !files.isEmpty(), StandardCharsets.UTF_8.name());
                helper.setFrom(Objects.requireNonNull(from));
                helper.setTo(Objects.requireNonNull(recipient));
                helper.setSubject(Objects.requireNonNull(subject));
                helper.setText(body, false);
                for (MailAttachment attachment : files) {
                    String type = StringUtils.hasText(attachment.contentType())
                            ? attachment.contentType()
                            : "application/octet-stream";
                    helper.addAttachment(attachment.fileName(), new ByteArrayResource(attachment.data()), type);
                }
                mailSender.send(mimeMessage);
                log.info("Уведомление {} отправлено на {}", reference, recipient);
            } catch (Exception ex) {
                log.error("Не удалось отправить уведомление {} на {}", reference, recipient, ex);
            }
        });
    }

    private String safe(String value) {
        return value == null ? "—" : value;
    }

    public record TicketAttachment(@NonNull String fileName, @NonNull byte[] data) {
    }
}


