package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentDto(
        UUID reservationId,
        String orderNumber,
        String concertTitle,
        Instant concertDate,
        int amountCents,
        String paymentStatus,
        String paymentMethod,
        Instant paidAt,
        Instant expiresAt,
        boolean onlineAvailable,
        String message,
        boolean cardPaymentAvailable,
        String payoutCardHolder,
        String payoutCardBank,
        String payoutCardNumber,
        boolean receiptUploadAvailable,
        boolean receiptSubmitted,
        Instant receiptUploadedAt,
        boolean bankMatched,
        Instant bankMatchedAt,
        boolean confirmAllowed,
        String receiptCheckStatus,
        Integer receiptAmountCents,
        Instant receiptPaidAt,
        Boolean receiptAmountMatches,
        String receiptCheckNote,
        String tipsLink,
        String concertSlug
) {
}
