package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.ReservationStatus;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.PaymentDto;
import com.surnekev.ticketing.dto.PaymentReviewDto;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import com.surnekev.ticketing.util.OrderNumbers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentReviewService {

    private final ReservationRepository reservationRepository;
    private final TicketRepository ticketRepository;
    private final ConcertAccess concertAccess;
    private final PaymentService paymentService;
    private final SeatHoldService seatHoldService;

    @Value("${seatmap.hold-ttl-seconds:86400}")
    private long holdTtlSeconds;

    public boolean requiresBankCheck(Reservation reservation) {
        if (reservation == null || paymentService.onlineAvailable()) {
            return false;
        }
        return reservation.getPaymentStatus() == PaymentStatus.AWAITING;
    }

    public boolean confirmAllowed(Reservation reservation) {
        return !requiresBankCheck(reservation) || reservation.getBankMatchedAt() != null;
    }

    public void assertCanConfirm(Reservation reservation) {
        if (!confirmAllowed(reservation)) {
            throw new IllegalArgumentException("Сначала отметьте, что перевод найден в банке");
        }
    }

    @Transactional(readOnly = true)
    public List<PaymentReviewDto> queue() {
        Long organizerId = concertAccess.scopedOrganizerId();
        return reservationRepository.findByPaymentStatus(PaymentStatus.AWAITING).stream()
                .filter(this::stillOpen)
                .filter(reservation -> belongsTo(reservation, organizerId))
                .filter(this::hasReservedTickets)
                .map(this::toDto)
                .sorted(queueOrder())
                .toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return queue().stream()
                .filter(item -> item.receiptSubmitted() && !item.bankMatched())
                .count();
    }

    @Transactional
    public PaymentDto markBankMatched(UUID reservationId) {
        concertAccess.assertCanManageReservationOrTicket(reservationId);
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ не найден"));
        if (!stillOpen(reservation) || reservation.getPaymentStatus() != PaymentStatus.AWAITING) {
            throw new IllegalArgumentException("Сверку можно отметить только у заказа, который ждёт оплату");
        }
        if (reservation.getExpiresAt() != null && reservation.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Срок брони истёк");
        }
        reservation.setBankMatchedAt(Instant.now());
        if (reservation.getPaymentReceiptPath() != null) {
            reservation.setPaymentReceiptStatus("MATCHED");
        }
        extendHold(reservation);
        reservationRepository.save(reservation);
        return paymentService.adminPayment(reservationId);
    }

    private boolean stillOpen(Reservation reservation) {
        ReservationStatus status = reservation.getStatus();
        return status == ReservationStatus.HELD
                || status == ReservationStatus.PARTIALLY_CONFIRMED
                || status == ReservationStatus.PARTIALLY_CANCELLED;
    }

    private boolean belongsTo(Reservation reservation, Long organizerId) {
        if (organizerId == null) {
            return true;
        }
        Concert concert = reservation.getConcert();
        return concert != null
                && concert.getOrganizer() != null
                && organizerId.equals(concert.getOrganizer().getId());
    }

    private boolean hasReservedTickets(Reservation reservation) {
        return ticketRepository.findAllByReservationId(reservation.getId()).stream()
                .anyMatch(ticket -> ticket.getStatus() == TicketStatus.RESERVED);
    }

    private Comparator<PaymentReviewDto> queueOrder() {
        return Comparator
                .comparing((PaymentReviewDto item) -> item.receiptSubmitted() && !item.bankMatched() ? 0 : 1)
                .thenComparing(item -> item.bankMatched() ? 1 : 0)
                .thenComparing(PaymentReviewDto::receiptUploadedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(PaymentReviewDto::createdAt, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private PaymentReviewDto toDto(Reservation reservation) {
        Concert concert = reservation.getConcert();
        int amount = reservation.getPaymentAmountCents() == null ? 0 : reservation.getPaymentAmountCents();
        return new PaymentReviewDto(
                reservation.getId(),
                OrderNumbers.of(reservation.getId()),
                concert == null ? null : concert.getId(),
                concert == null ? "Мероприятие" : concert.getTitle(),
                reservation.getBuyerName(),
                amount,
                reservation.getCreatedAt(),
                reservation.getExpiresAt(),
                PaymentReceiptService.receiptAccepted(reservation),
                reservation.getPaymentReceiptUploadedAt(),
                reservation.getBankMatchedAt() != null,
                reservation.getBankMatchedAt(),
                reservation.getPaymentReceiptCheckStatus(),
                reservation.getPaymentReceiptAmountCents(),
                reservation.getPaymentReceiptPaidAt(),
                reservation.getPaymentReceiptAmountMatches(),
                reservation.getPaymentReceiptCheckNote()
        );
    }

    private void extendHold(Reservation reservation) {
        Instant extended = Instant.now().plusSeconds(holdTtlSeconds);
        if (reservation.getExpiresAt() == null || reservation.getExpiresAt().isBefore(extended)) {
            reservation.setExpiresAt(extended);
        }
        Set<Long> seatIds = reservation.getSeats() == null
                ? Set.of()
                : reservation.getSeats().stream().map(Seat::getId).collect(Collectors.toSet());
        if (!seatIds.isEmpty()) {
            try {
                seatHoldService.refresh(seatIds);
            } catch (Exception ex) {
                log.warn("Не удалось продлить бронь мест после сверки в банке", ex);
            }
        }
    }
}
