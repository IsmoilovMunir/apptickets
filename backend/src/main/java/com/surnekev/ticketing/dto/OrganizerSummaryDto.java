package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.util.List;

public record OrganizerSummaryDto(
        Long id,
        String name,
        String username,
        String contactName,
        String phone,
        String email,
        boolean enabled,
        Instant createdAt,
        long eventsCount,
        long ticketsSold,
        long revenueCents,
        List<OrganizerEventDto> events,
        List<OrganizerStaffDto> staff,
        String payoutCardHolder,
        String payoutCardBank,
        String payoutCardNumber,
        String payoutCardMasked,
        boolean payoutCardEnabled,
        boolean tipsLinkEnabled,
        String tipsLink
) {
}
