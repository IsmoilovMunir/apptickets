package com.surnekev.ticketing.dto;

import java.util.List;

public record AuthResponse(
        String accessToken,
        long expiresIn,
        List<String> roles,
        Long organizerId,
        String organizerName
) {
}

