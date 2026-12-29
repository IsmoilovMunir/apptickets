package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Bulk-create restaurant tables in simple mode.
 * Tables are numbered after the last existing table: table 1 seat 1 … table N seat M.
 */
public record RestaurantTablesRequest(
        @NotNull Long concertId,
        Long sessionId,
        @NotNull Long categoryId,
        @NotNull @Min(1) @Max(300) Integer tablesCount,
        @NotNull @Min(1) @Max(30) Integer chairsPerTable
) {
}
