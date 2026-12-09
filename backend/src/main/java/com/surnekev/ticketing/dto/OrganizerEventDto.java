package com.surnekev.ticketing.dto;

import java.time.Instant;

public record OrganizerEventDto(
        Long id,
        String title,
        String slug,
        Instant concertDate,
        String venue,
        long ticketsSold,
        long revenueCents
) {
}
