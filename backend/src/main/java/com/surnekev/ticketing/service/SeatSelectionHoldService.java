package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatSelectionHold;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.CategoryQuantityRequest;
import com.surnekev.ticketing.dto.SeatStatusChangeEvent;
import com.surnekev.ticketing.dto.SelectionHoldRequest;
import com.surnekev.ticketing.dto.SelectionHoldResponse;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.SeatSelectionHoldRepository;
import com.surnekev.ticketing.websocket.SeatEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Временное удержание мест, пока покупатель выбирает билеты и заполняет данные.
 * Место получает статус HELD и недоступно другим покупателям до истечения срока.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeatSelectionHoldService {

    private final SeatSelectionHoldRepository holdRepository;
    private final SeatRepository seatRepository;
    private final ConcertRepository concertRepository;
    private final SeatEventPublisher seatEventPublisher;
    private final ConcertSessionService concertSessionService;

    @Value("${seatmap.selection-hold-seconds:900}")
    private long selectionHoldSeconds;

    public long selectionHoldSeconds() {
        return selectionHoldSeconds;
    }

    @Transactional
    public SelectionHoldResponse sync(Long concertId, SelectionHoldRequest request) {
        Concert concert = lockConcert(concertId);
        if (!concert.isPublished()) {
            throw new IllegalArgumentException("Concert not found");
        }
        releaseExpired(concertId, Instant.now());

        String token = normalizeToken(request.holdToken());
        if (token == null) {
            token = UUID.randomUUID().toString();
        }

        var session = concertSessionService.lookup(concertId, request.sessionId(), true);
        if (session != null && !session.isSalesOpen()) {
            throw new IllegalStateException("Продажа билетов на этот сеанс закрыта");
        }
        Long sessionId = session == null ? null : session.getId();

        List<SeatSelectionHold> ownHolds = holdsFor(concertId, token, sessionId);
        Map<Long, SeatSelectionHold> ownBySeat = ownHolds.stream()
                .collect(Collectors.toMap(SeatSelectionHold::getSeatId, hold -> hold));

        List<Seat> concertSeats = concertSessionService.seatsOf(concertId, sessionId, true);
        Map<Long, Seat> seatsById = concertSeats.stream().collect(Collectors.toMap(Seat::getId, seat -> seat));

        Set<Long> desired = new LinkedHashSet<>();
        if (request.seatIds() != null) {
            for (Long seatId : request.seatIds()) {
                Seat seat = seatsById.get(seatId);
                if (seat == null) {
                    throw new IllegalArgumentException("One or more seats not found");
                }
                if (seat.getTableNumber() == 0) {
                    continue;
                }
                desired.add(seatId);
            }
        }

        int danceFloorQuantity = request.danceFloorQuantity() == null ? 0 : Math.max(0, request.danceFloorQuantity());
        List<Long> danceFloorIds = chooseDanceFloor(concertSeats, ownBySeat.keySet(), danceFloorQuantity);
        desired.addAll(danceFloorIds);

        if (request.categoryQuantities() != null) {
            for (CategoryQuantityRequest quantity : request.categoryQuantities()) {
                if (quantity.quantity() <= 0) continue;
                desired.addAll(chooseCategory(concertId, sessionId, quantity, ownBySeat.keySet(), seatsById));
            }
        }

        if (desired.size() > 10) {
            throw new IllegalArgumentException("Maximum of 10 seats per reservation");
        }

        Map<Long, SeatSelectionHold> holdsBySeat = holdRepository.findBySeatIdIn(desired).stream()
                .collect(Collectors.toMap(SeatSelectionHold::getSeatId, hold -> hold));
        for (Long seatId : desired) {
            Seat seat = seatsById.get(seatId);
            SeatSelectionHold existing = holdsBySeat.get(seatId);
            boolean owned = existing != null && token.equals(existing.getHoldToken());
            if (owned) continue;
            if (existing != null || seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new IllegalStateException("Выбранные места уже заняты. Обновите схему и выберите другие.");
            }
        }

        Instant now = Instant.now();
        Instant expiresAt = ownHolds.stream()
                .map(SeatSelectionHold::getExpiresAt)
                .filter(expiry -> expiry.isAfter(now))
                .min(Comparator.naturalOrder())
                .orElse(now.plusSeconds(selectionHoldSeconds));

        List<Seat> released = new ArrayList<>();
        for (SeatSelectionHold hold : ownHolds) {
            if (!desired.contains(hold.getSeatId())) {
                holdRepository.delete(hold);
                Seat seat = seatsById.get(hold.getSeatId());
                if (seat != null && seat.getStatus() == SeatStatus.HELD) {
                    seat.setStatus(SeatStatus.AVAILABLE);
                    released.add(seat);
                }
            }
        }

        List<Seat> acquired = new ArrayList<>();
        List<SeatSelectionHold> savedHolds = new ArrayList<>();
        for (Long seatId : desired) {
            SeatSelectionHold hold = ownBySeat.get(seatId);
            if (hold == null) {
                hold = SeatSelectionHold.builder()
                        .seatId(seatId)
                        .concertId(concertId)
                        .sessionId(sessionId)
                        .holdToken(token)
                        .expiresAt(expiresAt)
                        .createdAt(now)
                        .build();
                Seat seat = seatsById.get(seatId);
                seat.setStatus(SeatStatus.HELD);
                acquired.add(seat);
            }
            hold.setExpiresAt(expiresAt);
            savedHolds.add(hold);
        }
        holdRepository.saveAll(savedHolds);
        seatRepository.saveAll(released);
        seatRepository.saveAll(acquired);

        if (desired.isEmpty()) {
            expiresAt = null;
        }

        publish(concertId, released, SeatStatus.AVAILABLE, null);
        publish(concertId, acquired, SeatStatus.HELD, expiresAt);

        List<Long> regularIds = desired.stream()
                .filter(id -> !danceFloorIds.contains(id))
                .toList();
        return new SelectionHoldResponse(token, expiresAt, regularIds, danceFloorIds, selectionHoldSeconds);
    }

    @Transactional(readOnly = true)
    public SelectionHoldResponse current(Long concertId, String holdToken) {
        return current(concertId, holdToken, null);
    }

    @Transactional(readOnly = true)
    public SelectionHoldResponse current(Long concertId, String holdToken, Long sessionId) {
        String token = normalizeToken(holdToken);
        if (token == null) {
            throw new IllegalArgumentException("Удержание не найдено");
        }
        Instant now = Instant.now();
        List<SeatSelectionHold> holds = holdsFor(concertId, token, sessionId).stream()
                .filter(hold -> hold.getExpiresAt().isAfter(now))
                .toList();
        if (holds.isEmpty()) {
            return new SelectionHoldResponse(token, null, List.of(), List.of(), selectionHoldSeconds);
        }
        Set<Long> ids = holds.stream().map(SeatSelectionHold::getSeatId).collect(Collectors.toSet());
        Map<Long, Seat> seats = seatRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(Seat::getId, seat -> seat));
        List<Long> regular = new ArrayList<>();
        List<Long> dance = new ArrayList<>();
        for (Long id : ids) {
            Seat seat = seats.get(id);
            if (seat != null && seat.getTableNumber() == 0) dance.add(id);
            else regular.add(id);
        }
        Instant expiresAt = holds.stream().map(SeatSelectionHold::getExpiresAt).min(Comparator.naturalOrder()).orElse(null);
        return new SelectionHoldResponse(token, expiresAt, regular, dance, selectionHoldSeconds);
    }

    @Transactional
    public void release(Long concertId, String holdToken) {
        lockConcert(concertId);
        String token = normalizeToken(holdToken);
        if (token == null) return;
        List<SeatSelectionHold> holds = holdRepository.findByConcertIdAndHoldToken(concertId, token);
        releaseHolds(holds);
    }

    /**
     * Снимает временное удержание с мест, которые переходят в заявку.
     * Места остаются в статусе HELD, дальше ими управляет заявка.
     */
    @Transactional
    public void consumeForReservation(Long concertId, Set<Long> seatIds, String holdToken) {
        if (seatIds == null || seatIds.isEmpty()) return;
        String token = normalizeToken(holdToken);
        List<SeatSelectionHold> holds = holdRepository.findBySeatIdIn(seatIds);
        Instant now = Instant.now();
        for (SeatSelectionHold hold : holds) {
            if (!hold.getConcertId().equals(concertId)) continue;
            boolean owned = token != null && token.equals(hold.getHoldToken());
            if (!owned && hold.getExpiresAt().isAfter(now)) {
                throw new IllegalStateException("Эти места уже заняты. Обновите страницу и выберите другие.");
            }
        }
        holdRepository.deleteAll(holds);
    }

    public Set<Long> heldSeatIds(Long concertId, String holdToken) {
        String token = normalizeToken(holdToken);
        if (token == null) return Set.of();
        Instant now = Instant.now();
        return holdRepository.findByConcertIdAndHoldToken(concertId, token).stream()
                .filter(hold -> hold.getExpiresAt().isAfter(now))
                .map(SeatSelectionHold::getSeatId)
                .collect(Collectors.toSet());
    }

    @Transactional
    public void releaseExpiredHolds() {
        List<SeatSelectionHold> expired = holdRepository.findByExpiresAtBefore(Instant.now());
        if (expired.isEmpty()) return;
        Map<Long, List<SeatSelectionHold>> byConcert = expired.stream()
                .collect(Collectors.groupingBy(SeatSelectionHold::getConcertId));
        byConcert.forEach((concertId, holds) -> {
            lockConcert(concertId);
            List<SeatSelectionHold> current = holdRepository.findBySeatIdIn(
                    holds.stream().map(SeatSelectionHold::getSeatId).toList());
            Instant now = Instant.now();
            releaseHolds(current.stream().filter(hold -> !hold.getExpiresAt().isAfter(now)).toList());
        });
    }

    private void releaseExpired(Long concertId, Instant now) {
        List<SeatSelectionHold> expired = holdRepository.findByConcertId(concertId).stream()
                .filter(hold -> !hold.getExpiresAt().isAfter(now))
                .toList();
        releaseHolds(expired);
    }

    private void releaseHolds(List<SeatSelectionHold> holds) {
        if (holds.isEmpty()) return;
        Set<Long> ids = holds.stream().map(SeatSelectionHold::getSeatId).collect(Collectors.toSet());
        Map<Long, List<Seat>> releasedByConcert = new HashMap<>();
        List<Seat> seats = new ArrayList<>(seatRepository.findByIdIn(ids));
        Map<Long, Long> concertBySeat = holds.stream()
                .collect(Collectors.toMap(SeatSelectionHold::getSeatId, SeatSelectionHold::getConcertId, (a, b) -> a));
        for (Seat seat : seats) {
            if (seat.getStatus() == SeatStatus.HELD) {
                seat.setStatus(SeatStatus.AVAILABLE);
                releasedByConcert.computeIfAbsent(concertBySeat.get(seat.getId()), key -> new ArrayList<>()).add(seat);
            }
        }
        seatRepository.saveAll(seats);
        holdRepository.deleteAll(holds);
        releasedByConcert.forEach((concertId, released) -> publish(concertId, released, SeatStatus.AVAILABLE, null));
    }

    private List<Long> chooseDanceFloor(List<Seat> concertSeats, Set<Long> ownSeatIds, int quantity) {
        if (quantity <= 0) return List.of();
        List<Seat> dance = concertSeats.stream()
                .filter(seat -> seat.getTableNumber() == 0)
                .sorted(Comparator.comparingInt(Seat::getChairNumber).thenComparing(Seat::getId))
                .toList();
        List<Long> chosen = new ArrayList<>();
        dance.stream()
                .filter(seat -> ownSeatIds.contains(seat.getId()))
                .limit(quantity)
                .forEach(seat -> chosen.add(seat.getId()));
        if (chosen.size() < quantity) {
            dance.stream()
                    .filter(seat -> !chosen.contains(seat.getId()))
                    .filter(seat -> seat.getStatus() == SeatStatus.AVAILABLE)
                    .limit(quantity - chosen.size())
                    .forEach(seat -> chosen.add(seat.getId()));
        }
        if (chosen.size() < quantity) {
            throw new IllegalStateException("Недостаточно свободных билетов на танцпол. Доступно: " + chosen.size());
        }
        return chosen;
    }

    private List<SeatSelectionHold> holdsFor(Long concertId, String token, Long sessionId) {
        List<SeatSelectionHold> holds = holdRepository.findByConcertIdAndHoldToken(concertId, token);
        if (sessionId == null) {
            return holds;
        }
        return holds.stream()
                .filter(hold -> hold.getSessionId() == null || sessionId.equals(hold.getSessionId()))
                .toList();
    }

    private List<Long> chooseCategory(Long concertId,
                                      Long sessionId,
                                      CategoryQuantityRequest quantity,
                                      Set<Long> ownSeatIds,
                                      Map<Long, Seat> seatsById) {
        List<Long> chosen = new ArrayList<>();
        ownSeatIds.stream()
                .map(seatsById::get)
                .filter(seat -> seat != null && seat.getCategory() != null && seat.getCategory().getId().equals(quantity.categoryId()))
                .sorted(Comparator.comparingInt(Seat::getTableNumber).thenComparingInt(Seat::getChairNumber).thenComparing(Seat::getId))
                .limit(quantity.quantity())
                .forEach(seat -> chosen.add(seat.getId()));
        if (chosen.size() < quantity.quantity()) {
            List<Seat> available = sessionId == null
                    ? seatRepository.findByConcertIdAndCategory_IdAndStatusOrderByTableNumberAscChairNumberAscIdAsc(
                            concertId, quantity.categoryId(), SeatStatus.AVAILABLE, PageRequest.of(0, quantity.quantity()))
                    : seatRepository.findBySessionIdAndCategory_IdAndStatusOrderByTableNumberAscChairNumberAscIdAsc(
                            sessionId, quantity.categoryId(), SeatStatus.AVAILABLE, PageRequest.of(0, quantity.quantity()));
            for (Seat seat : available) {
                if (chosen.size() >= quantity.quantity()) break;
                if (!chosen.contains(seat.getId())) chosen.add(seat.getId());
            }
        }
        if (chosen.size() < quantity.quantity()) {
            throw new IllegalStateException("Not enough available seats for category " + quantity.categoryId()
                    + ": requested " + quantity.quantity() + ", available " + chosen.size());
        }
        return chosen;
    }

    private Concert lockConcert(Long concertId) {
        return concertRepository.findByIdForUpdate(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
    }

    private String normalizeToken(String token) {
        if (!StringUtils.hasText(token)) return null;
        String value = token.trim();
        if (!value.matches("[A-Za-z0-9-]{8,64}")) {
            throw new IllegalArgumentException("Некорректный идентификатор удержания");
        }
        return value;
    }

    private void publish(Long concertId, List<Seat> seats, SeatStatus status, Instant expiresAt) {
        for (Seat seat : seats) {
            SeatStatus previous = status == SeatStatus.HELD ? SeatStatus.AVAILABLE : SeatStatus.HELD;
            seatEventPublisher.publishSeatStatus(concertId,
                    new SeatStatusChangeEvent(seat.getId(), previous, status, expiresAt));
        }
    }
}
