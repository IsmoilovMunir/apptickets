package com.surnekev.ticketing.dto;

import java.time.Instant;

public record CheckinSessionDto(
        Long sessionId,
        Instant startsAt,
        Instant guestStartTime
) {
}
