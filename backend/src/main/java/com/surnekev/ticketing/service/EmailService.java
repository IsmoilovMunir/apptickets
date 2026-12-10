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

    private boolean isConfigured() {
        if (mailSender instanceof JavaMailSenderImpl impl) {
            return StringUtils.hasText(impl.getHost());
        }
        return true;
    }

    private String buildBody(Reservation reservation, List<Ticket> confirmedTickets) {
        String concertTitle = safe(reservation.getConcert().getTitle());
        String dateTime = reservation.getConcert().getConcertDate() != null
                ? DATE_TIME_FORMATTER.format(reservation.getConcert().getConcertDate())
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
        String dateTime = reservation.getConcert().getConcertDate() != null
                ? DATE_TIME_FORMATTER.format(reservation.getConcert().getConcertDate())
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

    private String safe(String value) {
        return value == null ? "—" : value;
    }

    public record TicketAttachment(@NonNull String fileName, @NonNull byte[] data) {
    }
}


