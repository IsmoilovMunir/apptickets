package com.surnekev.ticketing.dto;

import java.time.Instant;

public record VenueDto(
        Long id,
        String name,
        String city,
        String address,
        Double lat,
        Double lon,
        String description,
        int eventsCount,
        int schemesCount,
        Instant createdAt,
        Instant updatedAt
) {
}
