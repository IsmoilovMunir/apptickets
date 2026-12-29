package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentReviewDto(
        UUID reservationId,
        String orderNumber,
        Long concertId,
        String concertTitle,
        String buyerName,
        int amountCents,
        Instant createdAt,
        Instant expiresAt,
        boolean receiptSubmitted,
        Instant receiptUploadedAt,
        boolean bankMatched,
        Instant bankMatchedAt,
        String receiptCheckStatus,
        Integer receiptAmountCents,
        Instant receiptPaidAt,
        Boolean receiptAmountMatches,
        String receiptCheckNote
) {
}
