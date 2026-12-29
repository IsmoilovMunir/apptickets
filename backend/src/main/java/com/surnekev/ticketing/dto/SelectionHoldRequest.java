package com.surnekev.ticketing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SelectionHoldRequest(
        Long sessionId,
        @Size(max = 64) String holdToken,
        @Size(max = 10) List<Long> seatIds,
        Integer danceFloorQuantity,
        @Valid @Size(max = 10) List<CategoryQuantityRequest> categoryQuantities
) {
}
