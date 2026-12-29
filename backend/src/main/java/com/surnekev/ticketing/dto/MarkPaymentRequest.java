package com.surnekev.ticketing.dto;

public record MarkPaymentRequest(
        String method,
        String reference
) {
}
