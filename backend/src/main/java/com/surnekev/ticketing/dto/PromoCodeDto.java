package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record PromoCodeDto(
        Long id,
        String code,
        int discountPercent,
        List<Long> applicableCategoryIds,
        boolean active,
        Instant validFrom,
        Instant validTo,
        Integer usageLimit,
        int usedCount,
        Instant createdAt,
        Instant updatedAt
) {
}
