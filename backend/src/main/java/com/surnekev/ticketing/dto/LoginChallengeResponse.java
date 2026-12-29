package com.surnekev.ticketing.dto;

public record LoginChallengeResponse(
        String status,
        String challengeId,
        long expiresIn,
        boolean telegramLinked,
        boolean codeSent,
        String telegramLink
) {
}
