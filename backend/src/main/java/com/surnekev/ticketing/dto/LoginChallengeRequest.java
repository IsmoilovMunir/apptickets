package com.surnekev.ticketing.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginChallengeRequest(
        @NotBlank String challengeId
) {
}
