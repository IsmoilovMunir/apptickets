package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.OrganizerPayout;
import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.PayoutStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.CreatePayoutRequest;
import com.surnekev.ticketing.dto.PayoutReportDto;
import com.surnekev.ticketing.repository.OrganizerPayoutRepository;
import com.surnekev.ticketing.repository.OrganizerRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayoutService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Moscow");

    private final TicketRepository ticketRepository;
    private final OrganizerRepository organizerRepository;
    private final OrganizerPayoutRepository payoutRepository;
    private final ConcertAccess concertAccess;

    @Transactional(readOnly = true)
    public PayoutReportDto report(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now(ZONE).minusDays(29) : from;
        LocalDate end = to == null ? LocalDate.now(ZONE) : to;
        Long scoped = concertAccess.scopedOrganizerId();
        Map<Long, Acc> rows = new LinkedHashMap<>();
        organizers(scoped).forEach(organizer -> rows.put(organizer.getId(), new Acc(organizer)));

        for (Ticket ticket : ticketRepository.findAll()) {
            Concert concert = concertOf(ticket);
            if (concert == null || concert.getOrganizer() == null) {
                continue;
            }
            Long organizerId = concert.getOrganizer().getId();
            if (scoped != null && !scoped.equals(organizerId)) {
                continue;
            }
            Acc acc = rows.computeIfAbsent(organizerId, id -> new Acc(concert.getOrganizer()));
            LocalDate day = dayOf(ticket);
            if (day == null || day.isBefore(start) || day.isAfter(end)) {
                continue;
            }
            int price = price(ticket);
            if (ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED) {
                acc.sold += 1;
                acc.gross += price;
            } else if (isRefund(ticket)) {
                acc.refunds += 1;
                acc.refund += price;
            }
        }

        List<OrganizerPayout> payouts = scoped == null
                ? payoutRepository.findAllByOrderByCreatedAtDesc()
                : payoutRepository.findByOrganizerIdOrderByCreatedAtDesc(scoped);
        Map<Long, Integer> paid = new LinkedHashMap<>();
        payouts.stream()
                .filter(item -> item.getStatus() == PayoutStatus.PAID)
                .filter(item -> !item.getPeriodTo().isBefore(start) && !item.getPeriodFrom().isAfter(end))
                .forEach(item -> paid.merge(item.getOrganizer().getId(), item.getAmountCents(), Integer::sum));

        List<PayoutReportDto.OrganizerPayoutRow> organizerRows = new ArrayList<>();
        int gross = 0;
        int refund = 0;
        int fee = 0;
        int due = 0;
        int paidTotal = 0;
        for (Acc acc : rows.values()) {
            int feeCents = feeOf(acc.gross - acc.refund, acc.organizer.getFeePercent());
            int dueCents = Math.max(0, acc.gross - acc.refund - feeCents);
            int paidCents = paid.getOrDefault(acc.organizer.getId(), 0);
            organizerRows.add(new PayoutReportDto.OrganizerPayoutRow(
                    acc.organizer.getId(),
                    acc.organizer.getName(),
                    acc.organizer.getFeePercent() == null ? 0 : acc.organizer.getFeePercent().doubleValue(),
                    acc.sold,
                    acc.gross,
                    acc.refunds,
                    acc.refund,
                    feeCents,
                    dueCents,
                    paidCents,
                    dueCents - paidCents
            ));
            gross += acc.gross;
            refund += acc.refund;
            fee += feeCents;
            due += dueCents;
            paidTotal += paidCents;
        }
        organizerRows.sort(Comparator.comparing(PayoutReportDto.OrganizerPayoutRow::organizerName, String.CASE_INSENSITIVE_ORDER));

        return new PayoutReportDto(
                start,
                end,
                gross,
                refund,
                fee,
                due,
                paidTotal,
                organizerRows,
                payouts.stream().map(this::toDto).toList()
        );
    }

    @Transactional
    public PayoutReportDto.PayoutDto create(CreatePayoutRequest request) {
        requireStaff();
        Organizer organizer = organizerRepository.findById(request.organizerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Организатор не найден"));
        PayoutReportDto report = report(request.from(), request.to());
        PayoutReportDto.OrganizerPayoutRow row = report.organizers().stream()
                .filter(item -> item.organizerId().equals(organizer.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("За период нет данных для выплаты"));
        if (row.balanceCents() <= 0) {
            throw new IllegalArgumentException("К выплате за этот период ничего не осталось");
        }
        OrganizerPayout payout = OrganizerPayout.builder()
                .organizer(organizer)
                .periodFrom(request.from())
                .periodTo(request.to())
                .grossCents(row.grossCents())
                .refundCents(row.refundCents())
                .feeCents(row.feeCents())
                .amountCents(row.balanceCents())
                .status(PayoutStatus.DRAFT)
                .note(request.note())
                .createdAt(Instant.now())
                .build();
        return toDto(payoutRepository.save(payout));
    }

    @Transactional
    public PayoutReportDto.PayoutDto markPaid(Long id) {
        requireStaff();
        OrganizerPayout payout = payoutRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Выплата не найдена"));
        payout.setStatus(PayoutStatus.PAID);
        payout.setPaidAt(Instant.now());
        return toDto(payoutRepository.save(payout));
    }

    @Transactional
    public void updateFee(Long organizerId, BigDecimal feePercent) {
        requireStaff();
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Организатор не найден"));
        organizer.setFeePercent(feePercent);
        organizerRepository.save(organizer);
    }

    private List<Organizer> organizers(Long scoped) {
        if (scoped != null) {
            return organizerRepository.findById(scoped).stream().toList();
        }
        return organizerRepository.findAll();
    }

    private PayoutReportDto.PayoutDto toDto(OrganizerPayout payout) {
        return new PayoutReportDto.PayoutDto(
                payout.getId(),
                payout.getOrganizer().getId(),
                payout.getOrganizer().getName(),
                payout.getPeriodFrom(),
                payout.getPeriodTo(),
                payout.getGrossCents(),
                payout.getRefundCents(),
                payout.getFeeCents(),
                payout.getAmountCents(),
                payout.getStatus().name(),
                payout.getNote(),
                payout.getPaidAt(),
                payout.getCreatedAt()
        );
    }

    private boolean isRefund(Ticket ticket) {
        if (ticket.getStatus() != TicketStatus.CANCELLED) {
            return false;
        }
        Reservation reservation = ticket.getReservation();
        if (reservation == null) {
            return false;
        }
        return reservation.getPaidAt() != null
                || reservation.getPaymentStatus() == PaymentStatus.PAID
                || reservation.getPaymentStatus() == PaymentStatus.REFUNDED;
    }

    private Concert concertOf(Ticket ticket) {
        if (ticket.getReservation() != null && ticket.getReservation().getConcert() != null) {
            return ticket.getReservation().getConcert();
        }
        return ticket.getSeat() == null ? null : ticket.getSeat().getConcert();
    }

    private LocalDate dayOf(Ticket ticket) {
        Instant instant = ticket.getIssuedAt();
        return instant == null ? null : instant.atZone(ZONE).toLocalDate();
    }

    private int price(Ticket ticket) {
        Seat seat = ticket.getSeat();
        if (seat == null || seat.getCategory() == null && seat.getPriceOverrideCents() == null) {
            return 0;
        }
        if (seat.getPriceOverrideCents() != null) {
            return seat.getPriceOverrideCents();
        }
        return seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
    }

    private int feeOf(int base, BigDecimal percent) {
        if (percent == null || base <= 0) {
            return 0;
        }
        return percent.multiply(BigDecimal.valueOf(base)).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValue();
    }

    private void requireStaff() {
        if (concertAccess.scopedOrganizerId() != null || !concertAccess.isPlatformStaff(concertAccess.currentUser())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Выплаты оформляют сотрудники платформы");
        }
    }

    private static final class Acc {
        private final Organizer organizer;
        private int sold;
        private int gross;
        private int refunds;
        private int refund;

        private Acc(Organizer organizer) {
            this.organizer = organizer;
        }
    }
}
