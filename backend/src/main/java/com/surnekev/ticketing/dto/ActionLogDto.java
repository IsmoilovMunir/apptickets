package com.surnekev.ticketing.dto;

import java.time.Instant;

public record ActionLogDto(
        Long id,
        String actor,
        String action,
        Long concertId,
        String concertTitle,
        String targetType,
        String targetId,
        String details,
        Instant createdAt
) {
}
