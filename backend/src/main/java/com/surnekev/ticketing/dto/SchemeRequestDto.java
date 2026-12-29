package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record SchemeRequestDto(
        Long id,
        Long organizerId,
        String organizerName,
        String organizerPhone,
        Long concertId,
        String concertTitle,
        String title,
        String comment,
        String contactEmail,
        String status,
        String adminComment,
        Long schemeId,
        String schemeName,
        String schemeStatus,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<FileDto> files
) {
    public record FileDto(
            Long id,
            String originalName,
            String contentType,
            long sizeBytes
    ) {
    }

    public record StatusRequest(String status, String adminComment) {
    }

    public record SchemeLinkRequest(Long schemeId) {
    }
}
