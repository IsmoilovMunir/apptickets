package com.surnekev.ticketing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateReservationRequest(
        @NotNull Long concertId,
        Long sessionId,
        @Size(max = 10) List<Long> seatIds,
        @Valid @Size(max = 10) List<CategoryQuantityRequest> categoryQuantities,
        @NotBlank(message = "Укажите имя") @Size(max = 255) String buyerName,
        @NotBlank(message = "Укажите телефон") @Size(max = 32) String buyerPhone,
        @NotBlank(message = "Укажите почту")
        @Email(message = "Укажите почту в формате name@mail.ru")
        @Size(max = 255) String buyerEmail,
        @Size(max = 64) String holdToken,
        @Size(max = 64) String promoCode
    ) {
    /**
     * Either seatIds or categoryQuantities must be provided (for seat map vs simple mode).
     */
    public boolean hasSeatSelection() {
        boolean hasSeats = seatIds != null && !seatIds.isEmpty();
        boolean hasCategories = categoryQuantities != null && !categoryQuantities.isEmpty()
                && categoryQuantities.stream().anyMatch(cq -> cq.quantity() > 0);
        return hasSeats || hasCategories;
    }
}

