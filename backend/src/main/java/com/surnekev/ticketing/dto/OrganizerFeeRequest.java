package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OrganizerFeeRequest(
        @NotNull Long organizerId,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal feePercent
) {
}
