package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record PromoPreviewRequest(
        @NotBlank String code,
        Long concertId,
        List<Long> seatIds,
        List<CategoryQuantityRequest> categoryQuantities
) {
}
