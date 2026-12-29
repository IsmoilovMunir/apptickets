package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.ConcertSchemeDto;
import com.surnekev.ticketing.dto.PriceColorDto;
import com.surnekev.ticketing.service.ConcertSchemeService;
import com.surnekev.ticketing.service.PriceColorService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/concerts/{concertId}")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class ConcertSchemeController {

    private final ConcertSchemeService concertSchemeService;
    private final PriceColorService priceColorService;

    @PostMapping("/scheme/{schemeId}")
    public ConcertSchemeDto.Assignment assign(@PathVariable Long concertId, @PathVariable Long schemeId) {
        return concertSchemeService.assign(concertId, schemeId);
    }

    @GetMapping("/scheme")
    public ConcertSchemeDto.Assignment assignment(@PathVariable Long concertId) {
        return concertSchemeService.assignment(concertId);
    }

    @GetMapping("/scheme-layout")
    public ConcertSchemeDto.Layout layout(@PathVariable Long concertId,
                                          @RequestParam(value = "sessionId", required = false) Long sessionId) {
        return concertSchemeService.layout(concertId, sessionId);
    }

    @GetMapping("/scheme-check")
    public ConcertSchemeDto.Check check(@PathVariable Long concertId,
                                        @RequestParam(value = "sessionId", required = false) Long sessionId) {
        return concertSchemeService.check(concertId, sessionId);
    }

    @PostMapping("/scheme-seats")
    public ConcertSchemeDto.Created createSeats(@PathVariable Long concertId,
                                                @RequestBody ConcertSchemeDto.CreateSeatsRequest request) {
        return concertSchemeService.createSeatsFromScheme(concertId, request);
    }

    @GetMapping("/scheme-seat-list")
    public java.util.List<com.surnekev.ticketing.dto.SeatDto> seatsForPricing(
            @PathVariable Long concertId,
            @RequestParam(value = "sessionId", required = false) Long sessionId) {
        return concertSchemeService.listSeatsForPricing(concertId, sessionId);
    }

    @GetMapping("/scheme-pricing-layout")
    public ConcertSchemeDto.PricingLayout pricingLayout(@PathVariable Long concertId,
                                                        @RequestParam(value = "sessionId", required = false) Long sessionId) {
        return concertSchemeService.pricingLayout(concertId, sessionId);
    }

    @PostMapping("/scheme-seat-pricing")
    public ConcertSchemeDto.SeatPricingSaved saveSeatPricing(@PathVariable Long concertId,
                                                            @RequestBody ConcertSchemeDto.SaveSeatPricingRequest request) {
        return concertSchemeService.saveSeatPricing(concertId, request);
    }

    @GetMapping("/price-colors")
    public java.util.List<PriceColorDto> priceColors(@PathVariable Long concertId) {
        return priceColorService.listAdmin(concertId);
    }

    @PostMapping("/price-colors")
    public java.util.List<PriceColorDto> savePriceColors(@PathVariable Long concertId,
                                                        @RequestBody java.util.List<PriceColorDto> colors) {
        return priceColorService.save(concertId, colors);
    }
}
