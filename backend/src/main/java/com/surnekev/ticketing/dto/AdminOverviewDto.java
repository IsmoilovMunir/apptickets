package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminOverviewDto(
        boolean platformStaff,
        boolean platformAdmin,
        Summary summary,
        List<EventItem> upcomingEvents,
        List<OrderItem> pendingOrders,
        List<RequestItem> schemeRequests,
        List<OrganizerItem> organizerSales,
        List<OrganizerItem> recentOrganizers,
        List<DaySales> salesByDay
) {
    public record Summary(
            int soldToday,
            long revenueTodayCents,
            int soldTotal,
            long revenueTotalCents,
            int pendingOrders,
            int pendingTickets,
            int upcomingEvents,
            int newSchemeRequests,
            int organizers
    ) {
    }

    public record EventItem(
            Long id,
            String title,
            String slug,
            Instant date,
            String venue,
            String posterUrl,
            boolean published,
            String organizerName,
            int capacity,
            int sold,
            int held,
            long revenueCents
    ) {
    }

    public record OrderItem(
            UUID id,
            String buyerName,
            String buyerPhone,
            Long concertId,
            String concertTitle,
            int ticketCount,
            long amountCents,
            Instant createdAt,
            Instant expiresAt,
            String status
    ) {
    }

    public record RequestItem(
            Long id,
            String title,
            String status,
            String organizerName,
            String adminComment,
            String schemeName,
            Instant updatedAt
    ) {
    }

    public record OrganizerItem(
            Long id,
            String name,
            boolean enabled,
            Instant createdAt,
            int eventsCount,
            int sold,
            long revenueCents
    ) {
    }

    public record DaySales(
            LocalDate date,
            int sold,
            long revenueCents
    ) {
    }
}
