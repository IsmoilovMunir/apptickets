package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record MailingPreviewDto(
        Long concertId,
        String concertTitle,
        String kind,
        String audience,
        String subject,
        String body,
        int recipientCount,
        List<Recipient> recipients
) {
    public record Recipient(
            String reservationId,
            String buyerName,
            String email,
            Instant sessionStartsAt
    ) {
    }
}
