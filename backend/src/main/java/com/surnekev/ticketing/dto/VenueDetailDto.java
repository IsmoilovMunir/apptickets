package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record VenueDetailDto(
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
        Instant updatedAt,
        List<VenueEventDto> events,
        List<VenueSchemeDto> schemes
) {
    public record VenueEventDto(
            Long id,
            String title,
            Instant concertDate,
            boolean published
    ) {
    }

    public record VenueSchemeDto(
            Long id,
            String name,
            String status,
            int seatsCount
    ) {
    }
}
