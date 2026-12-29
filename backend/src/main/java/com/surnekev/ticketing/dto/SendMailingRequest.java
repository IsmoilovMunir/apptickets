package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SendMailingRequest(
        @NotNull Long concertId,
        @NotBlank String kind,
        String audience,
        @NotBlank String subject,
        @NotBlank String body,
        Long sessionId
) {
}
