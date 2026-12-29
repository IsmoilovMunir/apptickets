package com.surnekev.ticketing.dto;

import com.surnekev.ticketing.domain.CheckinResult;

import java.time.Instant;

public record CheckinResponse(
        CheckinResult result,
        String buyerName,
        SeatDto seat,
        Instant checkedInAt,
        String concertTitle,
        Instant sessionStartsAt,
        String message
) {
}
