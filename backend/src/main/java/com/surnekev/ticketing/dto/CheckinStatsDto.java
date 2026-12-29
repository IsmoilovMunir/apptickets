package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record CheckinStatsDto(
        Long concertId,
        Long sessionId,
        String concertTitle,
        Instant sessionStartsAt,
        long sold,
        long entered,
        long remaining,
        int enteredPercent,
        List<CheckinHourDto> byHour
) {
}
