package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record SelectionHoldResponse(
        String holdToken,
        Instant expiresAt,
        List<Long> seatIds,
        List<Long> danceFloorSeatIds,
        long holdSeconds
) {
}
