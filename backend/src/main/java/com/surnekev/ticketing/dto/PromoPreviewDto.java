package com.surnekev.ticketing.dto;

public record PromoPreviewDto(
        String code,
        int discountPercent,
        int originalAmountCents,
        int discountedAmountCents,
        String message
) {
}
