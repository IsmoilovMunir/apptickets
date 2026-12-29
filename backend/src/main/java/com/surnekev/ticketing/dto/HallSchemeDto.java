package com.surnekev.ticketing.dto;

import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;

import java.time.Instant;

public record HallSchemeDto(
        Long id,
        String name,
        String venue,
        String city,
        String description,
        String status,
        String sourceType,
        int version,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        boolean hasSvg,
        int tablesCount,
        int seatsCount,
        boolean hasDanceFloor,
        Integer danceFloorCapacity,
        int errorsCount,
        int warningsCount,
        boolean publishable,
        SchemeMarkupAnalyzer.Report layout,
        Long venueId
) {
}
