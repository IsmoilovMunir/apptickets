package com.surnekev.ticketing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.GenericGenerator;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "reservations")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Reservation {

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "org.hibernate.id.UUIDGenerator")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "concert_id")
    private Concert concert;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ConcertSession session;

    @Column(name = "buyer_name")
    private String buyerName;

    @Column(name = "buyer_phone")
    private String buyerPhone;

    @Column(name = "buyer_email")
    private String buyerEmail;

    @Enumerated(EnumType.STRING)
    private ReservationStatus status;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "telegram_message_id")
    private Long telegramMessageId;

    @Column(name = "created_by")
    private String createdBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 32)
    @Builder.Default
    private PaymentStatus paymentStatus = PaymentStatus.AWAITING;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 32)
    private PaymentMethod paymentMethod;

    @Column(name = "payment_amount_cents")
    private Integer paymentAmountCents;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "payment_reference", length = 128)
    private String paymentReference;

    @Column(name = "promo_code_id")
    private Long promoCodeId;

    @Column(name = "discount_percent")
    private Integer discountPercent;

    @Column(name = "payout_card_holder")
    private String payoutCardHolder;

    @Column(name = "payout_card_bank", length = 128)
    private String payoutCardBank;

    @Column(name = "payout_card_number", length = 19)
    private String payoutCardNumber;

    @Column(name = "tips_link", length = 500)
    private String tipsLink;

    @Column(name = "payment_receipt_path")
    private String paymentReceiptPath;

    @Column(name = "payment_receipt_content_type", length = 64)
    private String paymentReceiptContentType;

    @Column(name = "payment_receipt_uploaded_at")
    private Instant paymentReceiptUploadedAt;

    @Column(name = "payment_receipt_status", length = 32)
    private String paymentReceiptStatus;

    @Column(name = "bank_matched_at")
    private Instant bankMatchedAt;

    @Column(name = "payment_receipt_check_status", length = 32)
    private String paymentReceiptCheckStatus;

    @Column(name = "payment_receipt_amount_cents")
    private Integer paymentReceiptAmountCents;

    @Column(name = "payment_receipt_paid_at")
    private Instant paymentReceiptPaidAt;

    @Column(name = "payment_receipt_amount_matches")
    private Boolean paymentReceiptAmountMatches;

    @Column(name = "payment_receipt_check_note", length = 500)
    private String paymentReceiptCheckNote;

    @ManyToMany
    @JoinTable(name = "reservation_seats",
            joinColumns = @JoinColumn(name = "reservation_id"),
            inverseJoinColumns = @JoinColumn(name = "seat_id"))
    @Builder.Default
    private Set<Seat> seats = new HashSet<>();
}

