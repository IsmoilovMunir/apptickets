package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CreatePayoutRequest(
        @NotNull Long organizerId,
        @NotNull LocalDate from,
        @NotNull LocalDate to,
        String note
) {
}
