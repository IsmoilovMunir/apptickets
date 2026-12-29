package com.surnekev.ticketing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PayoutReportDto(
        LocalDate from,
        LocalDate to,
        int grossCents,
        int refundCents,
        int feeCents,
        int dueCents,
        int paidCents,
        List<OrganizerPayoutRow> organizers,
        List<PayoutDto> payouts
) {
    public record OrganizerPayoutRow(
            Long organizerId,
            String organizerName,
            double feePercent,
            int sold,
            int grossCents,
            int refunds,
            int refundCents,
            int feeCents,
            int dueCents,
            int paidCents,
            int balanceCents
    ) {
    }

    public record PayoutDto(
            Long id,
            Long organizerId,
            String organizerName,
            LocalDate periodFrom,
            LocalDate periodTo,
            int grossCents,
            int refundCents,
            int feeCents,
            int amountCents,
            String status,
            String note,
            Instant paidAt,
            Instant createdAt
    ) {
    }
}
