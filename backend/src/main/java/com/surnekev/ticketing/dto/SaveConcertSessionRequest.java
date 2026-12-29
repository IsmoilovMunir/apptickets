package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record SaveConcertSessionRequest(
        @NotNull Instant startsAt,
        Instant eventStartTime,
        Instant guestStartTime,
        Boolean published,
        Boolean salesOpen,
        Long copyFromSessionId
) {
}
