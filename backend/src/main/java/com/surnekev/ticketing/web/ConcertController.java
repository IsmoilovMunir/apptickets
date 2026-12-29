package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.ConcertDto;
import com.surnekev.ticketing.dto.ConcertSessionDto;
import com.surnekev.ticketing.dto.SeatCategoryDto;
import com.surnekev.ticketing.dto.SeatCategoryWithAvailabilityDto;
import com.surnekev.ticketing.dto.PriceColorDto;
import com.surnekev.ticketing.dto.SeatDto;
import com.surnekev.ticketing.service.ConcertService;
import com.surnekev.ticketing.service.ConcertSessionService;
import com.surnekev.ticketing.service.PriceColorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/concerts")
@RequiredArgsConstructor
public class ConcertController {

    private final ConcertService concertService;
    private final ConcertSessionService concertSessionService;
    private final PriceColorService priceColorService;

    @GetMapping
    public List<ConcertDto> getAllConcerts() {
        return concertService.getAllConcerts();
    }

    @GetMapping("/{id}")
    public ConcertDto getConcert(@PathVariable Long id) {
        ConcertDto concert = concertService.getConcert(id);
        if (!concert.published()) {
            throw new IllegalArgumentException("Concert not found");
        }
        return concert;
    }

    @GetMapping("/slug/{slug}")
    public ConcertDto getConcertBySlug(@PathVariable String slug) {
        return concertService.getConcertBySlug(slug);
    }

    @GetMapping("/{id}/sessions")
    public List<ConcertSessionDto> getSessions(@PathVariable Long id) {
        requirePublished(id);
        return concertSessionService.listPublic(id);
    }

    @GetMapping("/slug/{slug}/sessions")
    public List<ConcertSessionDto> getSessionsBySlug(@PathVariable String slug) {
        ConcertDto concert = concertService.getConcertBySlug(slug);
        return concertSessionService.listPublic(concert.id());
    }

    @GetMapping("/{id}/price-colors")
    public List<PriceColorDto> getPriceColors(@PathVariable Long id) {
        return priceColorService.listPublic(id);
    }

    @GetMapping("/{id}/seats")
    public List<SeatDto> getSeats(@PathVariable Long id,
                                  @RequestParam(value = "sessionId", required = false) Long sessionId) {
        requirePublished(id);
        return concertService.listSeats(id, sessionId);
    }

    @GetMapping("/slug/{slug}/seats")
    public List<SeatDto> getSeatsBySlug(@PathVariable String slug,
                                        @RequestParam(value = "sessionId", required = false) Long sessionId) {
        ConcertDto concert = concertService.getConcertBySlug(slug);
        return concertService.listSeats(concert.id(), sessionId);
    }

    @GetMapping("/{id}/categories")
    public List<SeatCategoryDto> getCategories(@PathVariable Long id,
                                               @RequestParam(value = "sessionId", required = false) Long sessionId) {
        requirePublished(id);
        return concertService.listCategories(id, sessionId);
    }

    @GetMapping("/{id}/categories-with-availability")
    public List<SeatCategoryWithAvailabilityDto> getCategoriesWithAvailability(
            @PathVariable Long id,
            @RequestParam(value = "sessionId", required = false) Long sessionId) {
        requirePublished(id);
        return concertService.listCategoriesWithAvailability(id, sessionId);
    }

    @GetMapping("/slug/{slug}/categories")
    public List<SeatCategoryDto> getCategoriesBySlug(@PathVariable String slug,
                                                     @RequestParam(value = "sessionId", required = false) Long sessionId) {
        ConcertDto concert = concertService.getConcertBySlug(slug);
        return concertService.listCategories(concert.id(), sessionId);
    }

    @GetMapping("/slug/{slug}/categories-with-availability")
    public List<SeatCategoryWithAvailabilityDto> getCategoriesWithAvailabilityBySlug(
            @PathVariable String slug,
            @RequestParam(value = "sessionId", required = false) Long sessionId) {
        ConcertDto concert = concertService.getConcertBySlug(slug);
        return concertService.listCategoriesWithAvailability(concert.id(), sessionId);
    }

    private void requirePublished(Long id) {
        if (!concertService.getConcert(id).published()) {
            throw new IllegalArgumentException("Concert not found");
        }
    }
}

