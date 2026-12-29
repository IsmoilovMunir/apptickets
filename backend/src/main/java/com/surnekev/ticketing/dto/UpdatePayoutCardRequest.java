package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.Size;

public record UpdatePayoutCardRequest(
        @Size(max = 255) String holder,
        @Size(max = 128) String bank,
        @Size(max = 32) String number,
        @Size(max = 500) String tipsLink
) {
}
