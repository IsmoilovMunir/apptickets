package com.surnekev.ticketing.dto;

import java.util.List;

public record CheckinEventDto(
        Long concertId,
        String title,
        String organizerName,
        List<CheckinSessionDto> sessions
) {
}
