package com.surnekev.ticketing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminReportDto(
        Summary summary,
        List<DayRow> byDay,
        List<EventRow> byEvent,
        List<OrganizerRow> byOrganizer,
        List<ZoneRow> byZone,
        List<RefundRow> refunds,
        List<Option> events,
        List<Option> organizers,
        List<String> zones
) {
    public record Summary(
            int sold,
            long revenueCents,
            int used,
            int refunds,
            long refundCents
    ) {
    }

    public record DayRow(
            LocalDate date,
            int sold,
            long revenueCents,
            int refunds
    ) {
    }

    public record EventRow(
            Long id,
            String title,
            String organizerName,
            int sold,
            long revenueCents,
            int refunds,
            long refundCents
    ) {
    }

    public record OrganizerRow(
            Long id,
            String name,
            int events,
            int sold,
            long revenueCents,
            int refunds,
            long refundCents
    ) {
    }

    public record ZoneRow(
            String name,
            int sold,
            long revenueCents,
            int refunds,
            long refundCents
    ) {
    }

    public record RefundRow(
            UUID ticketId,
            String buyerName,
            String buyerPhone,
            Long concertId,
            String concertTitle,
            String zoneName,
            long priceCents,
            String issuedAt
    ) {
    }

    public record Option(
            Long id,
            String name
    ) {
    }
}
