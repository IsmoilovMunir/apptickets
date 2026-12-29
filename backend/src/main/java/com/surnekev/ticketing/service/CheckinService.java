package com.surnekev.ticketing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.CheckinLog;
import com.surnekev.ticketing.domain.CheckinResult;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.ConcertSession;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.CheckinEventDto;
import com.surnekev.ticketing.dto.CheckinHourDto;
import com.surnekev.ticketing.dto.CheckinResponse;
import com.surnekev.ticketing.dto.CheckinSessionDto;
import com.surnekev.ticketing.dto.CheckinStatsDto;
import com.surnekev.ticketing.dto.SeatDto;
import com.surnekev.ticketing.mapper.SeatMapper;
import com.surnekev.ticketing.repository.CheckinLogRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.ConcertSessionRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CheckinService {

    private static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru"))
            .withZone(MOSCOW);

    private final ConcertAccess concertAccess;
    private final ConcertRepository concertRepository;
    private final ConcertSessionRepository concertSessionRepository;
    private final TicketRepository ticketRepository;
    private final CheckinLogRepository checkinLogRepository;
    private final SeatMapper seatMapper;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<CheckinEventDto> listEvents() {
        AdminUser user = concertAccess.requireCheckinUser();
        List<Concert> concerts = concertAccess.isPlatformStaff(user)
                ? concertRepository.findAll()
                : concertRepository.findByOrganizerIdOrderByConcertDateDesc(user.getOrganizer().getId());
        return concerts.stream()
                .sorted(Comparator.comparing(Concert::getConcertDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toEvent)
                .toList();
    }

    @Transactional(readOnly = true)
    public CheckinStatsDto stats(Long concertId, Long sessionId) {
        AdminUser user = concertAccess.requireCheckinUser();
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Мероприятие не найдено"));
        if (!concertAccess.canCheckInConcert(user, concert)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этому мероприятию");
        }
        ConcertSession session = resolveSession(concert, sessionId);
        List<ConcertSession> sessions = concertSessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        boolean includeUnassigned = sessions.size() <= 1;
        Long resolvedSessionId = session == null ? null : session.getId();

        long sold = 0;
        long entered = 0;
        for (Object[] row : ticketRepository.countCheckinByStatus(concert.getId(), resolvedSessionId, includeUnassigned)) {
            TicketStatus status = (TicketStatus) row[0];
            long count = row[1] instanceof Number number ? number.longValue() : 0;
            if (status == TicketStatus.USED) {
                entered += count;
            }
            sold += count;
        }
        long remaining = Math.max(0, sold - entered);
        int percent = sold == 0 ? 0 : (int) Math.round(entered * 100.0 / sold);

        Map<String, Long> hours = new LinkedHashMap<>();
        DateTimeFormatter hourFormat = DateTimeFormatter.ofPattern("HH:00").withZone(MOSCOW);
        ticketRepository.findCheckinTimes(concert.getId(), resolvedSessionId, includeUnassigned).stream()
                .sorted()
                .forEach(time -> hours.merge(hourFormat.format(time), 1L, Long::sum));
        List<CheckinHourDto> byHour = hours.entrySet().stream()
                .map(entry -> new CheckinHourDto(entry.getKey(), entry.getValue()))
                .toList();

        return new CheckinStatsDto(
                concert.getId(),
                resolvedSessionId,
                concert.getTitle(),
                session != null ? session.getStartsAt() : concert.getConcertDate(),
                sold,
                entered,
                remaining,
                percent,
                byHour
        );
    }

    @Transactional(readOnly = true)
    public CheckinResponse preview(String token, Long concertId, Long sessionId) {
        return evaluate(token, concertId, sessionId, false, null);
    }

    @Transactional
    public CheckinResponse checkIn(String token, Long concertId, Long sessionId, String operator) {
        return evaluate(token, concertId, sessionId, true, operator);
    }

    private CheckinResponse evaluate(String token, Long concertId, Long sessionId, boolean markUsed, String operator) {
        AdminUser user = concertAccess.requireCheckinUser();
        Concert selectedConcert = concertRepository.findById(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Мероприятие не найдено"));
        if (!concertAccess.canCheckInConcert(user, selectedConcert)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этому мероприятию");
        }
        ConcertSession selectedSession = resolveSession(selectedConcert, sessionId);

        Ticket ticket = ticketRepository.findForCheckinByTicketToken(token).orElse(null);
        if (ticket == null) {
            return response(CheckinResult.INVALID, null, null, null, null, null, "Билет не найден");
        }

        Concert ticketConcert = concertOf(ticket);
        ConcertSession ticketSession = sessionOf(ticket);
        if (ticketConcert == null) {
            return response(CheckinResult.INVALID, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    null, null, "Билет недействителен");
        }
        if (!concertAccess.canCheckInConcert(user, ticketConcert)) {
            return response(CheckinResult.INVALID, null, null, null, null, null, "Билет другого организатора");
        }
        if (!selectedConcert.getId().equals(ticketConcert.getId())) {
            return response(CheckinResult.INVALID, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    ticketConcert.getTitle(), startsAt(ticketSession, ticketConcert),
                    "Билет другого мероприятия: " + ticketConcert.getTitle());
        }
        if (selectedSession != null && ticketSession != null && !selectedSession.getId().equals(ticketSession.getId())) {
            return response(CheckinResult.INVALID, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    ticketConcert.getTitle(), ticketSession.getStartsAt(),
                    "Билет другой даты: " + WHEN.format(ticketSession.getStartsAt()));
        }

        if (ticket.getStatus() == TicketStatus.CANCELLED || ticket.getStatus() == TicketStatus.RESERVED
                || ticket.getStatus() != TicketStatus.SOLD && ticket.getStatus() != TicketStatus.USED) {
            return response(CheckinResult.INVALID, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    ticketConcert.getTitle(), startsAt(ticketSession, ticketConcert), "Билет недействителен");
        }
        if (ticket.getStatus() == TicketStatus.USED) {
            return response(CheckinResult.DUPLICATE, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    ticketConcert.getTitle(), startsAt(ticketSession, ticketConcert), "Билет уже использован");
        }

        ensureGuestEntryOpen(ticketConcert, ticketSession != null ? ticketSession : selectedSession);

        if (!markUsed) {
            return response(CheckinResult.APPROVED, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                    ticketConcert.getTitle(), startsAt(ticketSession, ticketConcert), null);
        }

        ticket.setStatus(TicketStatus.USED);
        ticket.setCheckedInAt(Instant.now());
        ticket.setCheckedInBy(operator);
        ticketRepository.save(ticket);
        checkinLogRepository.save(CheckinLog.builder()
                .ticket(ticket)
                .result(CheckinResult.APPROVED)
                .operator(operator)
                .metadata(objectMapper.valueToTree(Map.of(
                        "concertId", selectedConcert.getId(),
                        "sessionId", selectedSession == null ? 0 : selectedSession.getId()
                )))
                .createdAt(ticket.getCheckedInAt())
                .build());
        return response(CheckinResult.APPROVED, ticket.getBuyerName(), seatDto(ticket), ticket.getCheckedInAt(),
                ticketConcert.getTitle(), startsAt(ticketSession, ticketConcert), null);
    }

    private ConcertSession resolveSession(Concert concert, Long sessionId) {
        List<ConcertSession> sessions = concertSessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        if (sessions.isEmpty()) {
            return null;
        }
        if (sessionId == null) {
            throw new IllegalArgumentException("Выберите дату мероприятия");
        }
        return concertSessionRepository.findByIdAndConcertId(sessionId, concert.getId())
                .orElseThrow(() -> new IllegalArgumentException("Дата мероприятия не найдена"));
    }

    private CheckinEventDto toEvent(Concert concert) {
        List<ConcertSession> sessions = concertSessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        List<CheckinSessionDto> sessionDtos = new ArrayList<>();
        if (sessions.isEmpty()) {
            sessionDtos.add(new CheckinSessionDto(null, concert.getConcertDate(), concert.getGuestStartTime()));
        } else {
            for (ConcertSession session : sessions) {
                sessionDtos.add(new CheckinSessionDto(session.getId(), session.getStartsAt(), session.getGuestStartTime()));
            }
        }
        String organizerName = concert.getOrganizer() == null ? null : concert.getOrganizer().getName();
        return new CheckinEventDto(concert.getId(), concert.getTitle(), organizerName, sessionDtos);
    }

    private void ensureGuestEntryOpen(Concert concert, ConcertSession session) {
        Instant opensAt = session != null && session.getGuestStartTime() != null
                ? session.getGuestStartTime()
                : concert.getGuestStartTime();
        boolean guestDoors = opensAt != null;
        if (opensAt == null) {
            opensAt = session != null && session.getEventStartTime() != null
                    ? session.getEventStartTime()
                    : concert.getEventStartTime();
        }
        if (opensAt == null) {
            opensAt = session != null && session.getStartsAt() != null
                    ? session.getStartsAt()
                    : concert.getConcertDate();
        }
        if (opensAt == null || !Instant.now().isBefore(opensAt)) {
            return;
        }
        String when = WHEN.format(opensAt);
        String message = guestDoors
                ? "Запуск гостей ещё не начался. Вход с " + when
                : "Мероприятие ещё не началось. Начало в " + when;
        throw new IllegalArgumentException(message);
    }

    private Concert concertOf(Ticket ticket) {
        Seat seat = ticket.getSeat();
        if (seat != null && seat.getConcert() != null) {
            return seat.getConcert();
        }
        return ticket.getReservation() == null ? null : ticket.getReservation().getConcert();
    }

    private ConcertSession sessionOf(Ticket ticket) {
        if (ticket.getSeat() != null && ticket.getSeat().getSession() != null) {
            return ticket.getSeat().getSession();
        }
        return ticket.getReservation() == null ? null : ticket.getReservation().getSession();
    }

    private Instant startsAt(ConcertSession session, Concert concert) {
        if (session != null && session.getStartsAt() != null) {
            return session.getStartsAt();
        }
        return concert.getConcertDate();
    }

    private SeatDto seatDto(Ticket ticket) {
        return ticket.getSeat() == null ? null : seatMapper.toDto(ticket.getSeat(), null);
    }

    private CheckinResponse response(CheckinResult result, String buyerName, SeatDto seat, Instant checkedInAt,
                                     String concertTitle, Instant sessionStartsAt, String message) {
        return new CheckinResponse(result, buyerName, seat, checkedInAt, concertTitle, sessionStartsAt, message);
    }
}
