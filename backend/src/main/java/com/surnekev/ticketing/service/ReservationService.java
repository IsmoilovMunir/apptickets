package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.ActionKind;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.ReservationStatus;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.CancelReservationRequest;
import com.surnekev.ticketing.dto.CategoryQuantityRequest;
import com.surnekev.ticketing.dto.CreateReservationRequest;
import com.surnekev.ticketing.dto.ReservationResponse;
import com.surnekev.ticketing.dto.SeatDto;
import com.surnekev.ticketing.dto.SeatStatusChangeEvent;
import com.surnekev.ticketing.mapper.SeatMapper;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import com.surnekev.ticketing.websocket.SeatEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final ConcertRepository concertRepository;
    private final SeatRepository seatRepository;
    private final SeatHoldService seatHoldService;
    private final SeatEventPublisher seatEventPublisher;
    private final SeatMapper seatMapper;
    private final TelegramService telegramService;
    private final TicketService ticketService;
    private final TicketRepository ticketRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EmailService emailService;
    private final SeatSelectionHoldService selectionHoldService;
    private final PaymentService paymentService;
    private final PaymentReviewService paymentReviewService;
    private final ConcertSessionService concertSessionService;
    private final ActionLogService actionLogService;
    private final PromoCodeService promoCodeService;

    private static final String SEATS_TAKEN = "Эти места уже заняты. Обновите страницу и выберите другие.";

    @Value("${seatmap.hold-ttl-seconds:86400}")
    private long holdTtlSeconds;

    private Set<Long> resolveSeatIds(CreateReservationRequest request, Long concertId, Long sessionId, Set<Long> ownHeldSeatIds) {
        if (request.seatIds() != null && !request.seatIds().isEmpty()) {
            return new HashSet<>(request.seatIds());
        }
        if (request.categoryQuantities() != null && !request.categoryQuantities().isEmpty()) {
            Set<Long> result = new HashSet<>();
            List<Seat> ownHeldSeats = ownHeldSeatIds.isEmpty()
                    ? List.of()
                    : new java.util.ArrayList<>(seatRepository.findByIdIn(ownHeldSeatIds));
            for (CategoryQuantityRequest cq : request.categoryQuantities()) {
                if (cq.quantity() <= 0) continue;
                List<Seat> chosen = new java.util.ArrayList<>(ownHeldSeats.stream()
                        .filter(seat -> seat.getCategory() != null && cq.categoryId().equals(seat.getCategory().getId()))
                        .filter(seat -> !result.contains(seat.getId()))
                        .sorted(java.util.Comparator.comparingInt(Seat::getTableNumber)
                                .thenComparingInt(Seat::getChairNumber)
                                .thenComparing(Seat::getId))
                        .limit(cq.quantity())
                        .toList());
                if (chosen.size() < cq.quantity()) {
                    List<Seat> available = sessionId == null
                            ? seatRepository.findByConcertIdAndCategory_IdAndStatusOrderByTableNumberAscChairNumberAscIdAsc(
                                    concertId, cq.categoryId(), SeatStatus.AVAILABLE, PageRequest.of(0, cq.quantity()))
                            : seatRepository.findBySessionIdAndCategory_IdAndStatusOrderByTableNumberAscChairNumberAscIdAsc(
                                    sessionId, cq.categoryId(), SeatStatus.AVAILABLE, PageRequest.of(0, cq.quantity()));
                    for (Seat seat : available) {
                        if (chosen.size() >= cq.quantity()) break;
                        if (chosen.stream().noneMatch(item -> item.getId().equals(seat.getId())) && !result.contains(seat.getId())) {
                            chosen.add(seat);
                        }
                    }
                }
                if (chosen.size() < cq.quantity()) {
                    throw new IllegalStateException("Not enough available seats for category " + cq.categoryId()
                            + ": requested " + cq.quantity() + ", available " + chosen.size());
                }
                chosen.stream().map(Seat::getId).forEach(result::add);
            }
            return result;
        }
        throw new IllegalArgumentException("Select at least one seat or category quantity");
    }

    @Transactional
    public ReservationResponse createReservation(CreateReservationRequest request) {
        if (!request.hasSeatSelection()) {
            throw new IllegalArgumentException("Select at least one seat or category quantity");
        }
        if (!StringUtils.hasText(request.buyerName())) {
            throw new IllegalArgumentException("Укажите имя");
        }
        String buyerPhone = RussianPhone.normalize(request.buyerPhone());
        if (buyerPhone == null) {
            throw new IllegalArgumentException("Телефон должен быть российским: +7 и 10 цифр");
        }
        String buyerEmail = request.buyerEmail() == null ? "" : request.buyerEmail().trim();
        if (!buyerEmail.matches("(?i)^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")) {
            throw new IllegalArgumentException("Укажите почту в формате name@mail.ru");
        }

        Concert concert = concertRepository.findByIdForUpdate(request.concertId())
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        if (!concert.isPublished()) {
            throw new IllegalArgumentException("Concert not found");
        }

        var session = concertSessionService.lookup(concert.getId(), request.sessionId(), true);
        if (session != null && !session.isSalesOpen()) {
            throw new IllegalStateException("Продажа билетов на этот сеанс закрыта");
        }
        Long sessionId = session == null ? null : session.getId();

        selectionHoldService.releaseExpiredHolds();
        Set<Long> ownHeldSeatIds = selectionHoldService.heldSeatIds(concert.getId(), request.holdToken());
        Set<Long> seatIds = resolveSeatIds(request, concert.getId(), sessionId, ownHeldSeatIds);
        if (seatIds.size() > 10) {
            throw new IllegalArgumentException("Maximum of 10 seats per reservation");
        }

        Set<Seat> seats = new HashSet<>(seatRepository.findByIdIn(seatIds));
        if (seats.size() != seatIds.size()) {
            throw new IllegalArgumentException("One or more seats not found");
        }

        if (seats.stream().anyMatch(seat -> !seat.getConcert().getId().equals(concert.getId()))) {
            throw new IllegalArgumentException("Seat does not belong to concert");
        }
        if (sessionId != null && seats.stream().anyMatch(seat -> seat.getSession() != null && !sessionId.equals(seat.getSession().getId()))) {
            throw new IllegalArgumentException("Seat does not belong to session");
        }

        if (seats.stream().anyMatch(seat -> seat.getStatus() == SeatStatus.SOLD || seat.getStatus() == SeatStatus.BLOCKED)) {
            throw new IllegalStateException(SEATS_TAKEN);
        }

        if (seats.stream().anyMatch(seat -> seat.getStatus() == SeatStatus.HELD && !ownHeldSeatIds.contains(seat.getId()))) {
            // Покупатель мог повторить отправку, не дождавшись ответа: возвращаем его же заявку.
            return findOwnReservation(request, seatIds)
                    .map(this::toResponse)
                    .orElseThrow(() -> new IllegalStateException(SEATS_TAKEN));
        }

        selectionHoldService.consumeForReservation(concert.getId(), seatIds, request.holdToken());

        UUID reservationId = UUID.randomUUID();
        lockSeats(seatIds, reservationId.toString());

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(holdTtlSeconds);

        Reservation reservation = Reservation.builder()
                .id(reservationId)
                .concert(concert)
                .session(session)
                .buyerName(request.buyerName().trim())
                .buyerPhone(buyerPhone)
                .buyerEmail(buyerEmail)
                .status(ReservationStatus.HELD)
                .expiresAt(expiresAt)
                .createdAt(now)
                .seats(seats)
                .build();
        snapshotPayoutCard(reservation, concert.getOrganizer());

        var previousStatuses = seats.stream().collect(Collectors.toMap(Seat::getId, Seat::getStatus));
        seats.forEach(seat -> seat.setStatus(SeatStatus.HELD));
        Reservation saved = reservationRepository.save(reservation);
        seatRepository.saveAll(seats);
        ticketService.createDraftTickets(saved);
        if (StringUtils.hasText(request.promoCode())) {
            var promo = promoCodeService.consume(request.promoCode());
            saved.setPromoCodeId(promo.getId());
            saved.setDiscountPercent(promo.getDiscountPercent());
            int original = seats.stream().mapToInt(seat -> seat.getPriceOverrideCents() != null
                    ? seat.getPriceOverrideCents()
                    : seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents()).sum();
            saved.setPaymentAmountCents(promoCodeService.discountedAmount(promo, List.copyOf(seats), original));
            reservationRepository.save(saved);
        }
        paymentService.init(saved);

        publishSeatEvents(concert.getId(), seats, previousStatuses, SeatStatus.HELD, expiresAt);

        telegramService.notifyReservationHold(saved);
        return toResponse(saved);
    }

    @Transactional
    public ReservationResponse confirmReservation(UUID reservationId, String operator) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            return toResponse(reservation);
        }
        if (reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.EXPIRED) {
            throw new IllegalStateException("Reservation cannot be confirmed in status " + reservation.getStatus());
        }
        paymentReviewService.assertCanConfirm(reservation);

        List<UUID> reservedTicketIds = ticketRepository.findAllByReservationId(reservationId).stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                .map(Ticket::getId)
                .toList();
        if (reservedTicketIds.isEmpty()) {
            return toResponse(reservation);
        }

        confirmTickets(reservedTicketIds, operator);
        Reservation updated = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        return toResponse(updated);
    }

    @Transactional
    public ReservationResponse cancelReservation(UUID reservationId, CancelReservationRequest request, boolean expired) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        if (reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.EXPIRED) {
            return toResponse(reservation);
        }
        if (reservation.getStatus() != ReservationStatus.HELD
                && reservation.getStatus() != ReservationStatus.PARTIALLY_CONFIRMED
                && reservation.getStatus() != ReservationStatus.PARTIALLY_CANCELLED) {
            throw new IllegalStateException("Reservation not cancellable in status " + reservation.getStatus());
        }

        List<UUID> reservedTicketIds = ticketRepository.findAllByReservationId(reservationId).stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                .map(Ticket::getId)
                .toList();
        if (reservedTicketIds.isEmpty()) {
            return toResponse(reservation);
        }

        cancelTickets(reservedTicketIds, request.operator(), request.reason(), expired);
        Reservation updated = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
        return toResponse(updated);
    }

    @Transactional
    public List<Ticket> confirmTickets(List<UUID> ticketIds, String operator) {
        List<Ticket> tickets = loadTickets(ticketIds);
        List<Ticket> actionable = tickets.stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                .toList();
        if (actionable.isEmpty()) {
            return List.of();
        }
        var grouped = actionable.stream().collect(Collectors.groupingBy(Ticket::getReservation));
        grouped.forEach((reservation, reservationTickets) -> paymentReviewService.assertCanConfirm(reservation));
        grouped.forEach((reservation, reservationTickets) -> {
            Set<Seat> seats = reservationTickets.stream()
                    .map(Ticket::getSeat)
                    .collect(Collectors.toSet());
            Map<Long, SeatStatus> previousStatuses = seats.stream()
                    .collect(Collectors.toMap(Seat::getId, Seat::getStatus));
            seats.forEach(seat -> seat.setStatus(SeatStatus.SOLD));
            seatRepository.saveAll(seats);
            seatHoldService.release(seats.stream().map(Seat::getId).collect(Collectors.toSet()));
            publishSeatEvents(reservation.getConcert().getId(), seats, previousStatuses, SeatStatus.SOLD, null);
        });

        ticketService.confirmTickets(actionable);
        grouped.forEach((reservation, reservationTickets) -> {
            recalculateReservationStatus(reservation, operator, false);
            actionLogService.record(
                    operator,
                    ActionKind.ORDER_CONFIRM,
                    reservation.getConcert(),
                    "reservation",
                    reservation.getId().toString(),
                    "Подтвержден заказ" + buyerSuffix(reservation) + ", билетов: " + reservationTickets.size()
            );
        });
        return actionable;
    }

    @Transactional
    public List<Ticket> cancelTickets(List<UUID> ticketIds, String operator, String reason, boolean expired) {
        List<Ticket> tickets = loadTickets(ticketIds);
        List<Ticket> actionable = tickets.stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                .toList();
        if (actionable.isEmpty()) {
            return List.of();
        }
        var grouped = actionable.stream().collect(Collectors.groupingBy(Ticket::getReservation));
        grouped.forEach((reservation, reservationTickets) -> {
            Set<Seat> seats = reservationTickets.stream()
                    .map(Ticket::getSeat)
                    .collect(Collectors.toSet());
            Map<Long, SeatStatus> previousStatuses = seats.stream()
                    .collect(Collectors.toMap(Seat::getId, Seat::getStatus));
            seats.forEach(seat -> seat.setStatus(SeatStatus.AVAILABLE));
            seatRepository.saveAll(seats);
            seatHoldService.release(seats.stream().map(Seat::getId).collect(Collectors.toSet()));
            publishSeatEvents(reservation.getConcert().getId(), seats, previousStatuses, SeatStatus.AVAILABLE, null);
        });

        ticketService.cancelTickets(actionable);
        grouped.keySet().forEach(reservation -> recalculateReservationStatus(reservation, operator, expired));
        return actionable;
    }

    @Transactional
    public List<Ticket> refundTickets(List<UUID> ticketIds, String operator, String reason) {
        List<Ticket> tickets = loadTickets(ticketIds);
        List<Ticket> actionable = tickets.stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.SOLD)
                .toList();
        if (actionable.isEmpty()) {
            return List.of();
        }
        var grouped = actionable.stream().collect(Collectors.groupingBy(Ticket::getReservation));
        grouped.forEach((reservation, reservationTickets) -> {
            Set<Seat> seats = reservationTickets.stream()
                    .map(Ticket::getSeat)
                    .collect(Collectors.toSet());
            Map<Long, SeatStatus> previousStatuses = seats.stream()
                    .collect(Collectors.toMap(Seat::getId, Seat::getStatus));
            seats.forEach(seat -> seat.setStatus(SeatStatus.AVAILABLE));
            seatRepository.saveAll(seats);
            seatHoldService.release(seats.stream().map(Seat::getId).collect(Collectors.toSet()));
            publishSeatEvents(reservation.getConcert().getId(), seats, previousStatuses, SeatStatus.AVAILABLE, null);
        });

        ticketService.cancelTickets(actionable);
        grouped.forEach((reservation, reservationTickets) -> {
            recalculateReservationStatus(reservation, operator, false);
            String reasonText = StringUtils.hasText(reason) ? ", причина: " + reason.trim() : "";
            actionLogService.record(
                    operator,
                    ActionKind.REFUND,
                    reservation.getConcert(),
                    "reservation",
                    reservation.getId().toString(),
                    "Возврат" + buyerSuffix(reservation) + ", билетов: " + reservationTickets.size() + reasonText
            );
        });
        
        // Отправляем email-уведомления о возврате для каждой резервации
        grouped.forEach((reservation, reservationTickets) -> {
            try {
                emailService.sendRefundNotification(reservation, reservationTickets, reason);
            } catch (Exception e) {
                log.warn("Failed to send refund notification email for reservation {}: {}", 
                        reservation.getId(), e.getMessage());
            }
        });
        
        log.info("Refunded {} tickets by operator {}: {}", actionable.size(), operator, reason);
        return actionable;
    }

    @Transactional
    public void expireReservation(UUID reservationId) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElse(null);
        if (reservation == null) {
            return;
        }
        List<UUID> reservedTicketIds = ticketRepository.findAllByReservationId(reservationId).stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                .map(Ticket::getId)
                .toList();
        if (reservedTicketIds.isEmpty()) {
            recalculateReservationStatus(reservation, "system", true);
            return;
        }
        cancelTickets(reservedTicketIds, "system", "expired", true);
    }

    private void publishSeatEvents(Long concertId,
                                   Set<Seat> seats,
                                   java.util.Map<Long, SeatStatus> previousStatuses,
                                   SeatStatus newStatus,
                                   Instant expiresAt) {
        seats.forEach(seat -> {
            SeatStatus oldStatus = previousStatuses.getOrDefault(seat.getId(), seat.getStatus());
            seatEventPublisher.publishSeatStatus(concertId,
                    new SeatStatusChangeEvent(seat.getId(), oldStatus, newStatus, expiresAt));
        });
    }

    private ReservationResponse toResponse(Reservation reservation) {
        List<SeatDto> seats = reservation.getSeats().stream()
                .map(seat -> seatMapper.toDto(seat, null))
                .toList();
        return new ReservationResponse(
                reservation.getId(),
                reservation.getStatus(),
                reservation.getExpiresAt(),
                seats,
                reservation.getPaymentStatus() == null ? "AWAITING" : reservation.getPaymentStatus().name(),
                reservation.getPaymentAmountCents(),
                "/pay/" + reservation.getId()
        );
    }

    /**
     * Занятость мест определяет база, и к этому моменту она проверена под блокировкой мероприятия.
     * Поэтому найденный в Redis ключ остался от незавершённого оформления, и его можно заменить.
     */
    private void lockSeats(Set<Long> seatIds, String reservationId) {
        if (!seatHoldService.acquire(seatIds, reservationId)) {
            log.warn("Replacing stale seat locks for seats {}", seatIds);
            seatHoldService.release(seatIds);
            if (!seatHoldService.acquire(seatIds, reservationId)) {
                throw new IllegalStateException(SEATS_TAKEN);
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    seatHoldService.releaseOwned(seatIds, reservationId);
                }
            }
        });
    }

    private Optional<Reservation> findOwnReservation(CreateReservationRequest request, Set<Long> seatIds) {
        return reservationRepository.findBySeatIdAndStatus(seatIds.iterator().next(), ReservationStatus.HELD).stream()
                .filter(res -> seatIdsMatch(res, seatIds))
                .filter(res -> buyersMatch(res, request))
                .findFirst();
    }

    private boolean seatIdsMatch(Reservation reservation, Set<Long> seatIds) {
        Set<Long> existing = reservation.getSeats().stream()
                .map(Seat::getId)
                .collect(Collectors.toSet());
        return existing.equals(seatIds);
    }

    private boolean buyersMatch(Reservation reservation, CreateReservationRequest request) {
        String existingPhone = RussianPhone.normalize(reservation.getBuyerPhone());
        String incomingPhone = RussianPhone.normalize(request.buyerPhone());
        boolean samePhone = existingPhone != null && existingPhone.equals(incomingPhone);
        return samePhone && equalsIgnoreBlank(reservation.getBuyerEmail(), request.buyerEmail());
    }

    private boolean equalsIgnoreBlank(String existing, String incoming) {
        String left = normalize(existing);
        String right = normalize(incoming);
        return left != null && left.equals(right);
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private List<Ticket> loadTickets(List<UUID> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return List.of();
        }
        List<UUID> uniqueIds = ticketIds.stream().distinct().toList();
        List<Ticket> tickets = ticketRepository.findAllByIdIn(uniqueIds);
        if (tickets.size() != uniqueIds.size()) {
            throw new IllegalArgumentException("One or more tickets not found");
        }
        return tickets;
    }

    private void ensureReservationStatusConstraint() {
        try {
            String fixConstraint = """
                    DO $$
                    BEGIN
                        ALTER TABLE reservations DROP CONSTRAINT IF EXISTS reservations_status_check;
                        ALTER TABLE reservations
                        ADD CONSTRAINT reservations_status_check
                        CHECK (status IN (
                            'HELD',
                            'PARTIALLY_CONFIRMED',
                            'PARTIALLY_CANCELLED',
                            'CONFIRMED',
                            'CANCELLED',
                            'EXPIRED'
                        ));
                    END $$;
                    """;
            jdbcTemplate.execute(fixConstraint);
            log.debug("Reservation status constraint ensured to include partial states.");
        } catch (Exception e) {
            log.warn("Failed to ensure reservation status constraint: {}", e.getMessage());
            // Не бросаем исключение, чтобы не прервать основную операцию
        }
    }

    private String buyerSuffix(Reservation reservation) {
        if (reservation == null || !StringUtils.hasText(reservation.getBuyerName())) {
            return "";
        }
        return " покупателя " + reservation.getBuyerName().trim();
    }

    private void recalculateReservationStatus(Reservation reservation, String operator, boolean expired) {
        List<Ticket> allTickets = ticketRepository.findAllByReservationId(reservation.getId());
        boolean hasReserved = allTickets.stream().anyMatch(ticket -> ticket.getStatus() == TicketStatus.RESERVED);
        boolean hasSold = allTickets.stream().anyMatch(ticket ->
                ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED);
        boolean hasCancelled = allTickets.stream().anyMatch(ticket -> ticket.getStatus() == TicketStatus.CANCELLED);

        ReservationStatus newStatus;
        if (hasReserved) {
            if (hasSold) {
                newStatus = ReservationStatus.PARTIALLY_CONFIRMED;
            } else if (hasCancelled) {
                newStatus = ReservationStatus.PARTIALLY_CANCELLED;
            } else {
                newStatus = ReservationStatus.HELD;
            }
        } else if (hasSold) {
            newStatus = ReservationStatus.CONFIRMED;
        } else {
            newStatus = expired ? ReservationStatus.EXPIRED : ReservationStatus.CANCELLED;
        }

        boolean statusChanged = newStatus != reservation.getStatus();
        if (statusChanged) {
            // Если новый статус требует PARTIALLY_CONFIRMED или PARTIALLY_CANCELLED,
            // убеждаемся, что ограничение в базе данных позволяет эти значения
            if (newStatus == ReservationStatus.PARTIALLY_CONFIRMED || newStatus == ReservationStatus.PARTIALLY_CANCELLED) {
                ensureReservationStatusConstraint();
            }

            reservation.setStatus(newStatus);
            if (newStatus == ReservationStatus.CONFIRMED
                    || newStatus == ReservationStatus.CANCELLED
                    || newStatus == ReservationStatus.EXPIRED) {
                reservation.setExpiresAt(Instant.now());
            }
            if (StringUtils.hasText(operator)) {
                reservation.setCreatedBy(operator);
            }
        }
        paymentService.sync(reservation);
        reservationRepository.save(reservation);
        if (statusChanged) {
            telegramService.notifyReservationStatus(reservation);
        }
    }

    private void snapshotPayoutCard(Reservation reservation, Organizer organizer) {
        if (organizer == null) {
            return;
        }
        if (organizer.isTipsLinkEnabled() && organizer.getTipsLink() != null) {
            reservation.setTipsLink(organizer.getTipsLink());
        }
        if (!organizer.isPayoutCardEnabled() || organizer.getPayoutCardNumber() == null || organizer.getPayoutCardHolder() == null) {
            return;
        }
        reservation.setPayoutCardHolder(organizer.getPayoutCardHolder());
        reservation.setPayoutCardBank(organizer.getPayoutCardBank());
        reservation.setPayoutCardNumber(organizer.getPayoutCardNumber());
    }
}

