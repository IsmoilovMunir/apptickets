package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.ConcertSession;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.ConcertSessionDto;
import com.surnekev.ticketing.dto.SaveConcertSessionRequest;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.ConcertSessionRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConcertSessionService {

    private final ConcertRepository concertRepository;
    private final ConcertSessionRepository sessionRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final ConcertAccess concertAccess;

    @Transactional(readOnly = true)
    public List<ConcertSessionDto> listPublic(Long concertId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        if (!concert.isPublished()) {
            throw new IllegalArgumentException("Concert not found");
        }
        List<ConcertSession> sessions = sessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concertId);
        if (sessions.isEmpty()) {
            return List.of(synthetic(concert));
        }
        return sessions.stream()
                .filter(ConcertSession::isPublished)
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public List<ConcertSessionDto> listManaged(Long concertId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        ensureDefault(concert);
        return sessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concertId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public ConcertSessionDto create(Long concertId, SaveConcertSessionRequest request) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        ensureDefault(concert);
        if (request == null || request.startsAt() == null) {
            throw new IllegalArgumentException("Укажите дату и время сеанса");
        }
        ConcertSession source = require(concert, request.copyFromSessionId());
        ConcertSession session = sessionRepository.save(ConcertSession.builder()
                .concert(concert)
                .startsAt(request.startsAt())
                .eventStartTime(request.eventStartTime())
                .guestStartTime(request.guestStartTime())
                .published(request.published() == null || request.published())
                .salesOpen(request.salesOpen() == null || request.salesOpen())
                .createdAt(Instant.now())
                .build());
        copySeats(source, session);
        syncConcertDate(concert);
        return toDto(session);
    }

    @Transactional
    public ConcertSessionDto update(Long concertId, Long sessionId, SaveConcertSessionRequest request) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        ConcertSession session = require(concert, sessionId);
        if (request == null || request.startsAt() == null) {
            throw new IllegalArgumentException("Укажите дату и время сеанса");
        }
        session.setStartsAt(request.startsAt());
        session.setEventStartTime(request.eventStartTime());
        session.setGuestStartTime(request.guestStartTime());
        if (request.published() != null) {
            session.setPublished(request.published());
        }
        if (request.salesOpen() != null) {
            session.setSalesOpen(request.salesOpen());
        }
        sessionRepository.save(session);
        syncConcertDate(concert);
        return toDto(session);
    }

    @Transactional
    public void delete(Long concertId, Long sessionId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        ConcertSession session = require(concert, sessionId);
        if (sessionRepository.countByConcertId(concertId) <= 1) {
            throw new IllegalStateException("У мероприятия должен остаться хотя бы один сеанс");
        }
        List<Seat> seats = seatRepository.findAllBySessionId(session.getId());
        if (seats.stream().anyMatch(seat -> seat.getStatus() == SeatStatus.SOLD || seat.getStatus() == SeatStatus.HELD)
                || (!seats.isEmpty()
                && ticketRepository.countActiveBySeatIds(seats.stream().map(Seat::getId).toList()) > 0)) {
            throw new IllegalStateException("По сеансу есть брони или проданные билеты, удалить его нельзя");
        }
        if (!seats.isEmpty()) {
            List<Long> ids = seats.stream().map(Seat::getId).toList();
            seatRepository.deleteReservationSeatsBySeatIds(ids);
            seatRepository.deleteAll(seats);
            seatRepository.flush();
        }
        sessionRepository.delete(session);
        syncConcertDate(concert);
    }

    @Transactional
    public ConcertSession createDefault(Concert concert) {
        return ensureDefault(concert);
    }

    @Transactional
    public void syncDefaultFromConcert(Concert concert) {
        ConcertSession session = ensureDefault(concert);
        if (concert.getConcertDate() != null) {
            session.setStartsAt(concert.getConcertDate());
        }
        session.setEventStartTime(concert.getEventStartTime());
        session.setGuestStartTime(concert.getGuestStartTime());
        sessionRepository.save(session);
    }

    @Transactional(readOnly = true)
    public ConcertSession lookup(Long concertId, Long sessionId, boolean publicOnly) {
        List<ConcertSession> sessions = sessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concertId);
        if (sessions.isEmpty()) {
            return null;
        }
        if (sessionId != null && sessionId > 0) {
            ConcertSession session = sessions.stream()
                    .filter(item -> item.getId().equals(sessionId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Сеанс не найден"));
            if (publicOnly && !session.isPublished()) {
                throw new IllegalArgumentException("Сеанс не найден");
            }
            return session;
        }
        if (publicOnly) {
            return sessions.stream().filter(ConcertSession::isPublished).findFirst().orElse(sessions.get(0));
        }
        return sessions.get(0);
    }

    @Transactional
    public ConcertSession require(Concert concert, Long sessionId) {
        ensureDefault(concert);
        ConcertSession session = lookup(concert.getId(), sessionId, false);
        if (session == null) {
            throw new IllegalArgumentException("Сеанс не найден");
        }
        return session;
    }

    public List<Seat> seatsOf(Long concertId, Long sessionId, boolean publicOnly) {
        ConcertSession session = lookup(concertId, sessionId, publicOnly);
        if (session == null) {
            return seatRepository.findAllByConcertId(concertId);
        }
        return seatRepository.findAllBySessionId(session.getId());
    }

    private ConcertSession ensureDefault(Concert concert) {
        List<ConcertSession> sessions = sessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        ConcertSession session;
        if (sessions.isEmpty()) {
            Instant startsAt = concert.getConcertDate() == null ? Instant.now() : concert.getConcertDate();
            session = sessionRepository.save(ConcertSession.builder()
                    .concert(concert)
                    .startsAt(startsAt)
                    .eventStartTime(concert.getEventStartTime())
                    .guestStartTime(concert.getGuestStartTime())
                    // Черновик скрывает само мероприятие; скрытый сеанс остался бы закрытым и после публикации.
                    .published(true)
                    .salesOpen(true)
                    .createdAt(Instant.now())
                    .build());
        } else {
            session = sessions.get(0);
        }
        attachOrphanSeats(concert.getId(), session);
        return session;
    }

    private void attachOrphanSeats(Long concertId, ConcertSession session) {
        List<Seat> orphans = seatRepository.findAllByConcertId(concertId).stream()
                .filter(seat -> seat.getSession() == null)
                .toList();
        if (orphans.isEmpty()) {
            return;
        }
        orphans.forEach(seat -> seat.setSession(session));
        seatRepository.saveAll(orphans);
    }

    private void copySeats(ConcertSession source, ConcertSession target) {
        List<Seat> sourceSeats = seatRepository.findAllBySessionId(source.getId());
        if (sourceSeats.isEmpty()) {
            sourceSeats = seatRepository.findAllByConcertId(source.getConcert().getId()).stream()
                    .filter(seat -> seat.getSession() == null || seat.getSession().getId().equals(source.getId()))
                    .toList();
        }
        List<Seat> copies = new ArrayList<>();
        for (Seat seat : sourceSeats) {
            copies.add(Seat.builder()
                    .concert(target.getConcert())
                    .session(target)
                    .tableNumber(seat.getTableNumber())
                    .chairNumber(seat.getChairNumber())
                    .category(seat.getCategory())
                    .priceOverrideCents(seat.getPriceOverrideCents())
                    .zoneName(seat.getZoneName())
                    .displayRowNumber(seat.getDisplayRowNumber())
                    .status(seat.getStatus() == SeatStatus.BLOCKED ? SeatStatus.BLOCKED : SeatStatus.AVAILABLE)
                    .blockedReason(seat.getStatus() == SeatStatus.BLOCKED ? seat.getBlockedReason() : null)
                    .build());
        }
        if (!copies.isEmpty()) {
            seatRepository.saveAll(copies);
        }
    }

    private void syncConcertDate(Concert concert) {
        List<ConcertSession> sessions = sessionRepository.findByConcertIdOrderByStartsAtAscIdAsc(concert.getId());
        ConcertSession first = sessions.stream().filter(ConcertSession::isPublished).findFirst()
                .orElse(sessions.isEmpty() ? null : sessions.get(0));
        if (first == null) {
            return;
        }
        concert.setConcertDate(first.getStartsAt());
        concert.setEventStartTime(first.getEventStartTime());
        concert.setGuestStartTime(first.getGuestStartTime());
        concertRepository.save(concert);
    }

    private ConcertSessionDto toDto(ConcertSession session) {
        List<Seat> seats = seatRepository.findAllBySessionId(session.getId());
        int available = (int) seats.stream().filter(seat -> seat.getStatus() == SeatStatus.AVAILABLE).count();
        int sold = (int) seats.stream().filter(seat -> seat.getStatus() == SeatStatus.SOLD).count();
        return new ConcertSessionDto(
                session.getId(),
                session.getConcert().getId(),
                session.getStartsAt(),
                session.getEventStartTime(),
                session.getGuestStartTime(),
                session.isPublished(),
                session.isSalesOpen(),
                seats.size(),
                available,
                sold
        );
    }

    private ConcertSessionDto synthetic(Concert concert) {
        List<Seat> seats = seatRepository.findAllByConcertId(concert.getId());
        int available = (int) seats.stream().filter(seat -> seat.getStatus() == SeatStatus.AVAILABLE).count();
        int sold = (int) seats.stream().filter(seat -> seat.getStatus() == SeatStatus.SOLD).count();
        Instant startsAt = concert.getConcertDate() == null ? Instant.now() : concert.getConcertDate();
        return new ConcertSessionDto(
                0L,
                concert.getId(),
                startsAt,
                concert.getEventStartTime(),
                concert.getGuestStartTime(),
                concert.isPublished(),
                true,
                seats.size(),
                available,
                sold
        );
    }

    private Concert findConcert(Long concertId) {
        return concertRepository.findById(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
    }
}
