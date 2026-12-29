package com.surnekev.ticketing.dto;

import java.time.Instant;

public record ConcertSessionDto(
        Long id,
        Long concertId,
        Instant startsAt,
        Instant eventStartTime,
        Instant guestStartTime,
        boolean published,
        boolean salesOpen,
        int seatCount,
        int availableCount,
        int soldCount
) {
}
