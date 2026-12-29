package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record PromoCodeRequest(
        @Size(max = 64) String code,
        @Min(1) @Max(100) Integer discountPercent,
        List<Long> applicableCategoryIds,
        Boolean active,
        Instant validFrom,
        Instant validTo,
        @Min(1) Integer usageLimit
) {
}
