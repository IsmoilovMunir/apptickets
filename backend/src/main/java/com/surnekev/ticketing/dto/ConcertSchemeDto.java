package com.surnekev.ticketing.dto;

import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;

import java.util.List;

public final class ConcertSchemeDto {

    private ConcertSchemeDto() {
    }

    public record Assignment(
            Long concertId,
            String salesSchemeUrl,
            Long schemeId,
            String schemeName,
            Integer schemeVersion,
            Integer libraryVersion,
            String libraryStatus,
            boolean updateAvailable
    ) {
    }

    public record Layout(
            Long concertId,
            boolean hasScheme,
            String salesSchemeUrl,
            Long schemeId,
            String schemeName,
            SchemeMarkupAnalyzer.Report layout,
            int existingSeats,
            boolean hasSoldSeats,
            List<TableDifference> differences
    ) {
    }

    public record TableDifference(
            int tableNumber,
            List<Integer> schemeChairs,
            List<Integer> databaseChairs,
            String message
    ) {
    }

    public record CreateSeatsRequest(
            Long categoryId,
            Integer danceFloorCapacity,
            Boolean replaceExisting,
            Long sessionId
    ) {
    }

    public record SeatPosition(int tableNumber, int chairNumber) {
    }

    public record Check(
            Long concertId,
            boolean hasScheme,
            int matchedCount,
            int missingInDatabaseCount,
            int missingOnSchemeCount,
            List<SeatPosition> matched,
            List<SeatPosition> missingInDatabase,
            List<SeatPosition> missingOnScheme,
            Integer schemeDanceFloorCapacity,
            int databaseDanceFloorSeats,
            boolean danceFloorMatches
    ) {
    }

    public record Created(int created, Check check) {
    }

    public record SeatPriceAssignment(
            int tableNumber,
            int chairNumber,
            Long categoryId,
            Integer priceOverrideCents
    ) {
    }

    public record PricingSeat(
            int tableNumber,
            int chairNumber,
            String zoneName,
            int displayRowNumber,
            Long seatId,
            Long categoryId,
            String categoryName,
            int priceCents,
            Integer priceOverrideCents,
            String status
    ) {
    }

    public record PricingLayout(
            boolean hasZones,
            boolean hasDanceFloor,
            Integer danceFloorCapacity,
            int danceFloorPriceCents,
            List<PricingSeat> seats
    ) {
    }

    public record SaveSeatPricingRequest(
            List<SeatPriceAssignment> seats,
            Long danceFloorCategoryId,
            Integer danceFloorPriceOverrideCents,
            Integer danceFloorCapacity,
            Long sessionId
    ) {
    }

    public record SeatPricingSaved(
            int created,
            int updated,
            int skipped,
            Check check
    ) {
    }
}
