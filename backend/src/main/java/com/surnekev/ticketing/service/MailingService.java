package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.BuyerMailing;
import com.surnekev.ticketing.domain.BuyerMailingRecipient;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.MailingAudience;
import com.surnekev.ticketing.domain.MailingKind;
import com.surnekev.ticketing.domain.MailingStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.MailingDto;
import com.surnekev.ticketing.dto.MailingPreviewDto;
import com.surnekev.ticketing.dto.SendMailingRequest;
import com.surnekev.ticketing.repository.BuyerMailingRecipientRepository;
import com.surnekev.ticketing.repository.BuyerMailingRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MailingService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm").withZone(ZONE).withLocale(Locale.forLanguageTag("ru"));

    private final ConcertRepository concertRepository;
    private final com.surnekev.ticketing.repository.ConcertSessionRepository concertSessionRepository;
    private final TicketRepository ticketRepository;
    private final BuyerMailingRepository mailingRepository;
    private final BuyerMailingRecipientRepository recipientRepository;
    private final ConcertAccess concertAccess;
    private final EmailService emailService;

    @Transactional(readOnly = true)
    public List<MailingDto> list(Long concertId) {
        Long scoped = concertAccess.scopedOrganizerId();
        List<BuyerMailing> mailings;
        if (concertId != null) {
            concertAccess.assertCanManage(concertId);
            mailings = mailingRepository.findByConcertIdOrderByCreatedAtDesc(concertId);
        } else if (scoped != null) {
            mailings = mailingRepository.findByConcertOrganizerIdOrderByCreatedAtDesc(scoped);
        } else {
            mailings = mailingRepository.findAllByOrderByCreatedAtDesc();
        }
        return mailings.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public MailingPreviewDto preview(Long concertId, String kind, String audience) {
        return preview(concertId, kind, audience, null);
    }

    @Transactional(readOnly = true)
    public MailingPreviewDto preview(Long concertId, String kind, String audience, Long sessionId) {
        Concert concert = concert(concertId);
        MailingKind mailingKind = parseKind(kind);
        MailingAudience mailingAudience = parseAudience(audience, mailingKind);
        List<MailingPreviewDto.Recipient> recipients = recipients(concert.getId(), mailingAudience, sessionId);
        Template template = template(concert, mailingKind, sessionId);
        return new MailingPreviewDto(
                concert.getId(),
                concert.getTitle(),
                mailingKind.name(),
                mailingAudience.name(),
                template.subject(),
                template.body(),
                recipients.size(),
                recipients
        );
    }

    @Transactional
    public MailingDto send(SendMailingRequest request) {
        Concert concert = concert(request.concertId());
        MailingKind kind = parseKind(request.kind());
        MailingAudience audience = parseAudience(request.audience(), kind);
        List<MailingPreviewDto.Recipient> recipients = recipients(concert.getId(), audience, request.sessionId());
        if (recipients.isEmpty()) {
            throw new IllegalArgumentException("Для этой рассылки нет покупателей с почтой");
        }
        if (!emailService.isConfigured()) {
            throw new IllegalArgumentException("Почтовый сервер не настроен, рассылка не отправлена");
        }
        String subject = request.subject().trim();
        String body = request.body().trim();
        BuyerMailing mailing = mailingRepository.save(BuyerMailing.builder()
                .concert(concert)
                .kind(kind)
                .audience(audience)
                .subject(subject)
                .body(body)
                .recipientCount(recipients.size())
                .sentCount(0)
                .failedCount(0)
                .status(MailingStatus.FAILED)
                .createdBy(concertAccess.currentUser().getUsername())
                .createdAt(Instant.now())
                .build());

        int sent = 0;
        int failed = 0;
        for (MailingPreviewDto.Recipient recipient : recipients) {
            String personalized = personalize(body, recipient);
            boolean ok = emailService.sendBuyerMail(recipient.email(), subject, personalized);
            recipientRepository.save(BuyerMailingRecipient.builder()
                    .mailing(mailing)
                    .reservationId(recipient.reservationId() == null ? null : java.util.UUID.fromString(recipient.reservationId()))
                    .buyerName(recipient.buyerName())
                    .email(recipient.email())
                    .status(ok ? "SENT" : "FAILED")
                    .error(ok ? null : "Письмо не отправлено")
                    .build());
            if (ok) {
                sent += 1;
            } else {
                failed += 1;
            }
        }
        mailing.setSentCount(sent);
        mailing.setFailedCount(failed);
        mailing.setSentAt(Instant.now());
        mailing.setStatus(failed == 0 ? MailingStatus.SENT : sent == 0 ? MailingStatus.FAILED : MailingStatus.PARTIAL);
        return toDto(mailingRepository.save(mailing));
    }

    private Concert concert(Long concertId) {
        if (concertId == null) {
            throw new IllegalArgumentException("Выберите мероприятие");
        }
        concertAccess.assertCanManage(concertId);
        return concertRepository.findById(concertId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено"));
    }

    private List<MailingPreviewDto.Recipient> recipients(Long concertId, MailingAudience audience, Long sessionId) {
        Map<String, MailingPreviewDto.Recipient> unique = new LinkedHashMap<>();
        for (Ticket ticket : ticketRepository.findAll()) {
            Concert concert = concertOf(ticket);
            if (concert == null || !concertId.equals(concert.getId())) {
                continue;
            }
            if (!matches(ticket.getStatus(), audience) || !matchesSession(ticket, concertId, sessionId)) {
                continue;
            }
            Reservation reservation = ticket.getReservation();
            String email = reservation == null ? null : reservation.getBuyerEmail();
            if (!StringUtils.hasText(email)) {
                continue;
            }
            String key = email.trim().toLowerCase(Locale.ROOT);
            unique.putIfAbsent(key, new MailingPreviewDto.Recipient(
                    reservation.getId() == null ? null : reservation.getId().toString(),
                    StringUtils.hasText(ticket.getBuyerName()) ? ticket.getBuyerName() : reservation.getBuyerName(),
                    email.trim(),
                    sessionStartsAt(ticket)
            ));
        }
        return new ArrayList<>(unique.values());
    }

    private boolean matches(TicketStatus status, MailingAudience audience) {
        if (status == TicketStatus.SOLD || status == TicketStatus.USED) {
            return true;
        }
        return audience == MailingAudience.WITH_HOLDS && status == TicketStatus.RESERVED;
    }

    private Concert concertOf(Ticket ticket) {
        if (ticket.getReservation() != null && ticket.getReservation().getConcert() != null) {
            return ticket.getReservation().getConcert();
        }
        return ticket.getSeat() == null ? null : ticket.getSeat().getConcert();
    }

    private boolean matchesSession(Ticket ticket, Long concertId, Long sessionId) {
        if (sessionId == null) {
            return true;
        }
        Long actual = sessionIdOf(ticket);
        if (actual != null) {
            return sessionId.equals(actual);
        }
        var sessions = concertSessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concertId);
        return !sessions.isEmpty() && sessionId.equals(sessions.get(0).getId());
    }

    private Long sessionIdOf(Ticket ticket) {
        if (ticket.getReservation() != null && ticket.getReservation().getSession() != null) {
            return ticket.getReservation().getSession().getId();
        }
        return ticket.getSeat() == null || ticket.getSeat().getSession() == null
                ? null
                : ticket.getSeat().getSession().getId();
    }

    private java.time.Instant sessionStartsAt(Ticket ticket) {
        if (ticket.getReservation() != null && ticket.getReservation().getSession() != null) {
            return ticket.getReservation().getSession().getStartsAt();
        }
        if (ticket.getSeat() != null && ticket.getSeat().getSession() != null) {
            return ticket.getSeat().getSession().getStartsAt();
        }
        return null;
    }

    private String eventWhen(Concert concert, Long sessionId) {
        if (sessionId != null) {
            return concertSessionRepository.findByIdAndConcertId(sessionId, concert.getId())
                    .map(session -> session.getStartsAt() == null ? "уточняется" : WHEN.format(session.getStartsAt()))
                    .orElseThrow(() -> new IllegalArgumentException("Сеанс не найден"));
        }
        var sessions = concertSessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        if (sessions.size() == 1 && sessions.get(0).getStartsAt() != null) {
            return WHEN.format(sessions.get(0).getStartsAt());
        }
        if (sessions.size() > 1) {
            return "{date}";
        }
        return concert.getConcertDate() == null ? "уточняется" : WHEN.format(concert.getConcertDate());
    }

    private Template template(Concert concert, MailingKind kind, Long sessionId) {
        String title = concert.getTitle() == null ? "мероприятие" : concert.getTitle();
        String when = eventWhen(concert, sessionId);
        String venue = StringUtils.hasText(concert.getVenue()) ? concert.getVenue() : "площадка уточняется";
        return switch (kind) {
            case DATE_CHANGE -> new Template(
                    "Изменение даты: " + title,
                    """
                            Здравствуйте, {name}!

                            Дата мероприятия «%s» изменилась.
                            Новая дата и время: %s
                            Место проведения: %s

                            Ваши билеты остаются действительными. Если новая дата вам не подходит, ответьте на это письмо.

                            С уважением,
                            команда App Tickit
                            """.formatted(title, when, venue)
            );
            case CANCELLATION -> new Template(
                    "Отмена мероприятия: " + title,
                    """
                            Здравствуйте, {name}!

                            Мероприятие «%s» отменено.
                            Дата, которая была указана ранее: %s
                            Место проведения: %s

                            По вопросам возврата ответьте на это письмо или свяжитесь с организатором.

                            С уважением,
                            команда App Tickit
                            """.formatted(title, when, venue)
            );
            case REMINDER -> new Template(
                    "Напоминание: " + title,
                    """
                            Здравствуйте, {name}!

                            Напоминаем о мероприятии «%s».
                            Дата и время: %s
                            Место проведения: %s

                            Возьмите с собой билет: QR-код можно показать с телефона или распечатать заранее.

                            С уважением,
                            команда App Tickit
                            """.formatted(title, when, venue)
            );
            case CUSTOM -> new Template(
                    title,
                    """
                            Здравствуйте, {name}!

                            Сообщение по мероприятию «%s».
                            Дата и время: %s
                            Место проведения: %s

                            С уважением,
                            команда App Tickit
                            """.formatted(title, when, venue)
            );
        };
    }

    private String personalize(String body, MailingPreviewDto.Recipient recipient) {
        String name = StringUtils.hasText(recipient.buyerName()) ? recipient.buyerName().trim() : "покупатель";
        String date = recipient.sessionStartsAt() == null ? "уточняется" : WHEN.format(recipient.sessionStartsAt());
        return body.replace("{name}", name).replace("{date}", date);
    }

    private MailingKind parseKind(String kind) {
        try {
            return MailingKind.valueOf((kind == null ? "REMINDER" : kind).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный тип рассылки");
        }
    }

    private MailingAudience parseAudience(String audience, MailingKind kind) {
        if (StringUtils.hasText(audience)) {
            try {
                return MailingAudience.valueOf(audience.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Неизвестная аудитория рассылки");
            }
        }
        return kind == MailingKind.REMINDER ? MailingAudience.TICKET_HOLDERS : MailingAudience.WITH_HOLDS;
    }

    private MailingDto toDto(BuyerMailing mailing) {
        Concert concert = mailing.getConcert();
        return new MailingDto(
                mailing.getId(),
                concert == null ? null : concert.getId(),
                concert == null ? null : concert.getTitle(),
                mailing.getKind().name(),
                mailing.getAudience().name(),
                mailing.getSubject(),
                mailing.getRecipientCount(),
                mailing.getSentCount(),
                mailing.getFailedCount(),
                mailing.getStatus().name(),
                mailing.getCreatedBy(),
                mailing.getCreatedAt(),
                mailing.getSentAt()
        );
    }

    private record Template(String subject, String body) {
    }
}
