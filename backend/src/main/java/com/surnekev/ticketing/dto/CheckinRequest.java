package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CheckinRequest(
        @NotBlank String ticketToken,
        @NotNull Long concertId,
        Long sessionId
) {
}
