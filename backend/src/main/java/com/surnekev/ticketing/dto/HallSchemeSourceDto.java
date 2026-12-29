package com.surnekev.ticketing.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;

public record HallSchemeSourceDto(
        Long id,
        String name,
        String status,
        String mode,
        int version,
        JsonNode source,
        String svg,
        SchemeMarkupAnalyzer.Report layout
) {
}
