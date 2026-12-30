package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.PaymentMethod;
import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.PaymentDto;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.util.CardNumbers;
import com.surnekev.ticketing.util.OrderNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final ReservationRepository reservationRepository;
    private final TicketRepository ticketRepository;
    private final ConcertAccess concertAccess;
    private final PromoCodeService promoCodeService;
    private final com.surnekev.ticketing.repository.PromoCodeRepository promoCodeRepository;

    @Value("${payment.provider:}")
    private String paymentProvider;

    @Transactional
    public void init(Reservation reservation) {
        reservation.setPaymentStatus(PaymentStatus.AWAITING);
        if (reservation.getPromoCodeId() == null || reservation.getPaymentAmountCents() == null) {
            reservation.setPaymentAmountCents(amountOf(tickets(reservation.getId()), false));
        }
        reservationRepository.save(reservation);
    }

    @Transactional
    public void sync(Reservation reservation) {
        List<Ticket> tickets = tickets(reservation.getId());
        boolean sold = tickets.stream().anyMatch(ticket ->
                ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED);
        boolean reserved = tickets.stream().anyMatch(ticket -> ticket.getStatus() == TicketStatus.RESERVED);
        if (sold) {
            if (reservation.getPaymentStatus() != PaymentStatus.PAID) {
                reservation.setPaymentStatus(PaymentStatus.PAID);
                if (reservation.getPaymentMethod() == null) {
                    reservation.setPaymentMethod(PaymentMethod.MANUAL);
                }
                if (reservation.getPaidAt() == null) {
                    reservation.setPaidAt(Instant.now());
                }
            }
            reservation.setPaymentAmountCents(discounted(reservation, amountOf(tickets, true)));
        } else if (!reserved) {
            reservation.setPaymentStatus(reservation.getPaymentStatus() == PaymentStatus.PAID
                    || reservation.getPaidAt() != null
                    ? PaymentStatus.REFUNDED
                    : PaymentStatus.CANCELLED);
            reservation.setPaymentAmountCents(0);
        } else if (reservation.getPaymentStatus() != PaymentStatus.PAID) {
            reservation.setPaymentStatus(PaymentStatus.AWAITING);
            reservation.setPaymentAmountCents(discounted(reservation, amountOf(tickets, false)));
        }
    }

    @Transactional(readOnly = true)
    public PaymentDto publicPayment(UUID reservationId) {
        return toDto(find(reservationId), false);
    }

    @Transactional(readOnly = true)
    public PaymentDto adminPayment(UUID reservationId) {
        concertAccess.assertCanManageReservationOrTicket(reservationId);
        return toDto(find(reservationId), true);
    }

    @Transactional
    public PaymentDto startOnline(UUID reservationId) {
        Reservation reservation = find(reservationId);
        if (reservation.getPaymentStatus() == PaymentStatus.PAID) {
            return toDto(reservation, false);
        }
        if (reservation.getPaymentStatus() == PaymentStatus.CANCELLED || reservation.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new IllegalArgumentException("Этот заказ уже закрыт");
        }
        if (!onlineAvailable()) {
            return toDto(reservation, false);
        }
        reservation.setPaymentMethod(PaymentMethod.ONLINE);
        reservation.setPaymentReference("online-" + reservation.getId());
        reservationRepository.save(reservation);
        return toDto(reservation, false);
    }

    @Transactional
    public PaymentDto markPaid(UUID reservationId, String method, String reference) {
        concertAccess.assertCanManageReservationOrTicket(reservationId);
        Reservation reservation = find(reservationId);
        if (reservation.getPaymentStatus() == PaymentStatus.CANCELLED || reservation.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new IllegalArgumentException("Нельзя отметить оплату закрытого заказа");
        }
        boolean sold = tickets(reservationId).stream().anyMatch(ticket ->
                ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED);
        if (!sold) {
            throw new IllegalArgumentException("Сначала подтвердите заказ. Оплату можно отметить только у подтверждённого заказа");
        }
        reservation.setPaymentStatus(PaymentStatus.PAID);
        reservation.setPaymentMethod(parseMethod(method));
        reservation.setPaymentReference(trim(reference));
        reservation.setPaidAt(Instant.now());
        reservation.setPaymentAmountCents(discounted(reservation, amountOf(tickets(reservationId), true)));
        reservationRepository.save(reservation);
        return toDto(reservation, true);
    }

    public boolean onlineAvailable() {
        return StringUtils.hasText(paymentProvider);
    }

    private PaymentDto toDto(Reservation reservation, boolean admin) {
        String message;
        CardSnapshot card = cardOf(reservation);
        boolean manualAwaiting = reservation.getPaymentStatus() == PaymentStatus.AWAITING && !onlineAvailable();
        boolean cardPaymentAvailable = manualAwaiting && card.configured();
        String tipsLink = manualAwaiting ? tipsLinkOf(reservation) : null;
        if (reservation.getPaymentStatus() == PaymentStatus.PAID) {
            message = "Оплата получена.";
        } else if (reservation.getPaymentStatus() == PaymentStatus.AWAITING) {
            if (onlineAvailable()) {
                message = "Оплатите заказ онлайн. После оплаты билеты придут на почту.";
            } else if (PaymentReceiptService.receiptAccepted(reservation)) {
                message = "Чек получен. Организатор сверит перевод в банке и подтвердит заказ.";
            } else if (tipsLink != null) {
                message = "Оплатите точную сумму через tips.tips. После проверки оплаты билеты придут на почту.";
            } else if (cardPaymentAvailable) {
                message = "Переведите точную сумму на карту организатора. После проверки оплаты билеты придут на почту.";
            } else {
                message = "Заявка принята. Дождитесь ответа менеджера: оплату сейчас подтверждают вручную.";
            }
        } else if (reservation.getPaymentStatus() == PaymentStatus.REFUNDED) {
            message = "Оплата возвращена.";
        } else {
            message = "Заказ закрыт без оплаты.";
        }
        if (admin && reservation.getPaymentReference() != null) {
            message = message + " Номер платежа: " + reservation.getPaymentReference();
        }
        return new PaymentDto(
                reservation.getId(),
                OrderNumbers.of(reservation.getId()),
                title(reservation),
                date(reservation),
                amount(reservation),
                statusName(reservation),
                methodName(reservation),
                reservation.getPaidAt(),
                reservation.getExpiresAt(),
                onlineAvailable(),
                message,
                cardPaymentAvailable,
                cardPaymentAvailable ? card.holder() : null,
                cardPaymentAvailable ? card.bank() : null,
                cardPaymentAvailable ? CardNumbers.format(card.number()) : null,
                manualAwaiting && (cardPaymentAvailable || tipsLink != null),
                PaymentReceiptService.receiptAccepted(reservation),
                reservation.getPaymentReceiptUploadedAt(),
                reservation.getBankMatchedAt() != null,
                reservation.getBankMatchedAt(),
                onlineAvailable()
                        || reservation.getPaymentStatus() != PaymentStatus.AWAITING
                        || reservation.getBankMatchedAt() != null,
                reservation.getPaymentReceiptCheckStatus(),
                reservation.getPaymentReceiptAmountCents(),
                reservation.getPaymentReceiptPaidAt(),
                reservation.getPaymentReceiptAmountMatches(),
                reservation.getPaymentReceiptCheckNote(),
                tipsLink,
                reservation.getConcert() == null ? null : reservation.getConcert().getSlug()
        );
    }

    public int amountCents(Reservation reservation) {
        return amount(reservation);
    }

    public boolean receiptUploadAllowed(Reservation reservation) {
        if (reservation.getPaymentStatus() != PaymentStatus.AWAITING || onlineAvailable()) {
            return false;
        }
        return cardOf(reservation).configured() || tipsLinkOf(reservation) != null;
    }

    @Transactional(readOnly = true)
    public String publicTipsLink(UUID reservationId) {
        Reservation reservation = find(reservationId);
        String link = reservation.getPaymentStatus() == PaymentStatus.AWAITING && !onlineAvailable()
                ? tipsLinkOf(reservation)
                : null;
        if (link == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Оплата через tips.tips недоступна");
        }
        return link;
    }

    public static String tipsLinkOf(Reservation reservation) {
        Organizer organizer = reservation.getConcert() == null ? null : reservation.getConcert().getOrganizer();
        if (organizer == null || !organizer.isTipsLinkEnabled()) {
            return null;
        }
        if (StringUtils.hasText(reservation.getTipsLink())) {
            return reservation.getTipsLink();
        }
        return StringUtils.hasText(organizer.getTipsLink()) ? organizer.getTipsLink() : null;
    }

    private CardSnapshot cardOf(Reservation reservation) {
        Organizer organizer = reservation.getConcert() == null ? null : reservation.getConcert().getOrganizer();
        if (organizer == null || !organizer.isPayoutCardEnabled()) {
            return CardSnapshot.empty();
        }
        if (reservation.getPayoutCardNumber() != null && reservation.getPayoutCardHolder() != null) {
            return new CardSnapshot(
                    reservation.getPayoutCardHolder(),
                    reservation.getPayoutCardBank(),
                    reservation.getPayoutCardNumber()
            );
        }
        if (organizer.getPayoutCardNumber() != null && organizer.getPayoutCardHolder() != null) {
            return new CardSnapshot(
                    organizer.getPayoutCardHolder(),
                    organizer.getPayoutCardBank(),
                    organizer.getPayoutCardNumber()
            );
        }
        return CardSnapshot.empty();
    }

    private record CardSnapshot(String holder, String bank, String number) {
        static CardSnapshot empty() {
            return new CardSnapshot(null, null, null);
        }

        boolean configured() {
            return holder != null && number != null;
        }
    }

    private Reservation find(UUID id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ не найден"));
    }

    private List<Ticket> tickets(UUID reservationId) {
        return ticketRepository.findAllByReservationId(reservationId);
    }

    private int amountOf(List<Ticket> tickets, boolean soldOnly) {
        return tickets.stream()
                .filter(ticket -> soldOnly
                        ? ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED
                        : ticket.getStatus() != TicketStatus.CANCELLED)
                .mapToInt(this::price)
                .sum();
    }

    private int price(Ticket ticket) {
        Seat seat = ticket.getSeat();
        if (seat == null) {
            return 0;
        }
        if (seat.getPriceOverrideCents() != null) {
            return seat.getPriceOverrideCents();
        }
        return seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
    }

    private int amount(Reservation reservation) {
        if (reservation.getPaymentAmountCents() != null) {
            return reservation.getPaymentAmountCents();
        }
        return discounted(reservation, amountOf(tickets(reservation.getId()), reservation.getPaymentStatus() == PaymentStatus.PAID));
    }

    private int discounted(Reservation reservation, int amount) {
        if (reservation.getPromoCodeId() != null) {
            var promo = promoCodeRepository.findById(reservation.getPromoCodeId()).orElse(null);
            if (promo != null) {
                List<Seat> seats = tickets(reservation.getId()).stream()
                        .map(Ticket::getSeat)
                        .filter(seat -> seat != null)
                        .toList();
                return promoCodeService.discountedAmount(promo, seats, amount);
            }
        }
        Integer percent = reservation.getDiscountPercent();
        if (percent == null || percent <= 0) {
            return amount;
        }
        return Math.max(0, amount - Math.round(amount * percent / 100f));
    }

    private String title(Reservation reservation) {
        return reservation.getConcert() == null ? "Мероприятие" : reservation.getConcert().getTitle();
    }

    private java.time.Instant date(Reservation reservation) {
        if (reservation.getSession() != null && reservation.getSession().getStartsAt() != null) {
            return reservation.getSession().getStartsAt();
        }
        return reservation.getConcert() == null ? null : reservation.getConcert().getConcertDate();
    }

    private String statusName(Reservation reservation) {
        return reservation.getPaymentStatus() == null ? PaymentStatus.AWAITING.name() : reservation.getPaymentStatus().name();
    }

    private String methodName(Reservation reservation) {
        return reservation.getPaymentMethod() == null ? null : reservation.getPaymentMethod().name();
    }

    private PaymentMethod parseMethod(String method) {
        if (!StringUtils.hasText(method)) {
            return PaymentMethod.MANUAL;
        }
        try {
            return PaymentMethod.valueOf(method.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный способ оплаты");
        }
    }

    private String trim(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > 128 ? trimmed.substring(0, 128) : trimmed;
    }
}
