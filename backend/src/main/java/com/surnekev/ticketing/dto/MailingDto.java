package com.surnekev.ticketing.dto;

import java.time.Instant;

public record MailingDto(
        Long id,
        Long concertId,
        String concertTitle,
        String kind,
        String audience,
        String subject,
        int recipientCount,
        int sentCount,
        int failedCount,
        String status,
        String createdBy,
        Instant createdAt,
        Instant sentAt
) {
}
