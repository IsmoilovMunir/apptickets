package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.ConcertDto;
import com.surnekev.ticketing.dto.CreateConcertRequest;
import com.surnekev.ticketing.dto.SeatCategoryDto;
import com.surnekev.ticketing.dto.SeatCategoryWithAvailabilityDto;
import com.surnekev.ticketing.dto.SeatDto;
import com.surnekev.ticketing.dto.UpdateConcertRequest;
import com.surnekev.ticketing.mapper.SeatMapper;
import com.surnekev.ticketing.domain.SeatSelectionHold;
import com.surnekev.ticketing.repository.BuyerMailingRecipientRepository;
import com.surnekev.ticketing.repository.BuyerMailingRepository;
import com.surnekev.ticketing.repository.CheckinLogRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.OrganizerRepository;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.SeatSelectionHoldRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ConcertService {

    private final ConcertRepository concertRepository;
    private final OrganizerRepository organizerRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final ReservationRepository reservationRepository;
    private final CheckinLogRepository checkinLogRepository;
    private final BuyerMailingRepository buyerMailingRepository;
    private final BuyerMailingRecipientRepository buyerMailingRecipientRepository;
    private final ConcertAccess concertAccess;
    private final SeatMapper seatMapper;
    private final SeatHoldService seatHoldService;
    private final SeatSelectionHoldRepository selectionHoldRepository;
    private final ConcertSchemeService concertSchemeService;
    private final VenueService venueService;
    private final ConcertSessionService concertSessionService;

    @Transactional(readOnly = true)
    public ConcertDto getConcert(Long id) {
        Concert concert = concertRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        return toDto(concert);
    }

    @Transactional(readOnly = true)
    public ConcertDto getConcertBySlug(String slug) {
        Concert concert = concertRepository.findBySlug(slug)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        if (!concert.isPublished()) {
            throw new IllegalArgumentException("Concert not found");
        }
        return toDto(concert);
    }

    @Transactional(readOnly = true)
    public List<ConcertDto> getAllConcerts() {
        return concertRepository.findAll().stream()
                .filter(Concert::isPublished)
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public void assertManaged(Long id) {
        concertAccess.assertCanManage(id);
    }

    @Transactional(readOnly = true)
    public List<ConcertDto> getManagedConcerts() {
        Long organizerId = concertAccess.scopedOrganizerId();
        List<Concert> concerts = organizerId == null
                ? concertRepository.findAll()
                : concertRepository.findByOrganizerIdOrderByConcertDateDesc(organizerId);
        return concerts.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public ConcertDto createConcert(CreateConcertRequest request) {
        // Проверяем уникальность slug
        if (concertRepository.findBySlug(request.slug()).isPresent()) {
            throw new IllegalArgumentException("Concert with slug '" + request.slug() + "' already exists");
        }
        concertSchemeService.rejectOrganizerSchemeUrl(request.salesSchemeUrl(), null);

        Concert concert = Concert.builder()
                .title(request.title())
                .slug(request.slug())
                .description(request.description())
                .concertDate(request.concertDate())
                .eventStartTime(request.eventStartTime())
                .guestStartTime(request.guestStartTime())
                .venue(request.venue())
                .city(request.city())
                .venueLat(request.venueLat())
                .venueLon(request.venueLon())
                .currency(request.currency())
                .ageRestriction(request.ageRestriction())
                .eventType(request.eventType())
                .posterUrl(request.posterUrl())
                .salesSchemeUrl(request.salesSchemeUrl())
                .simpleMode(request.simpleMode() != null && request.simpleMode())
                .telegramManagerChatIds(request.telegramManagerChatIds())
                .published(request.published() == null || request.published())
                .createdAt(Instant.now())
                .build();
        if (request.venueId() != null && request.venueId() > 0) {
            venueService.bindConcert(concert, request.venueId());
        }

        Long organizerId = concertAccess.scopedOrganizerId();
        if (organizerId == null && request.organizerId() != null
                && concertAccess.isPlatformStaff(concertAccess.currentUser())) {
            organizerId = request.organizerId();
        }
        if (organizerId != null) {
            concert.setOrganizer(organizerRepository.getReferenceById(organizerId));
        }

        concert = concertRepository.save(concert);
        concertSessionService.createDefault(concert);
        return toDto(concert);
    }

    @Transactional
    public ConcertDto updateConcert(Long id, UpdateConcertRequest request) {
        concertAccess.assertCanManage(id);
        Concert concert = concertRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));

        // Проверяем уникальность slug если он изменяется
        if (request.slug() != null && !request.slug().equals(concert.getSlug())) {
            if (concertRepository.findBySlug(request.slug()).isPresent()) {
                throw new IllegalArgumentException("Concert with slug '" + request.slug() + "' already exists");
            }
            concert.setSlug(request.slug());
        }

        if (request.title() != null) concert.setTitle(request.title());
        if (request.description() != null) concert.setDescription(request.description());
        if (request.concertDate() != null) concert.setConcertDate(request.concertDate());
        if (request.eventStartTime() != null) concert.setEventStartTime(request.eventStartTime());
        if (request.guestStartTime() != null) concert.setGuestStartTime(request.guestStartTime());
        if (request.venueId() != null && request.venueId() > 0) {
            venueService.bindConcert(concert, request.venueId());
        } else {
            if (request.venueId() != null) {
                concert.setVenueId(null);
            }
            if (request.venue() != null) concert.setVenue(request.venue());
            if (request.city() != null) concert.setCity(request.city());
            if (request.venueLat() != null) concert.setVenueLat(request.venueLat());
            if (request.venueLon() != null) concert.setVenueLon(request.venueLon());
        }
        if (request.currency() != null) concert.setCurrency(request.currency());
        if (request.ageRestriction() != null) concert.setAgeRestriction(request.ageRestriction());
        if (request.eventType() != null) concert.setEventType(request.eventType());
        if (request.posterUrl() != null) concert.setPosterUrl(request.posterUrl());
        if (request.salesSchemeUrl() != null) {
            concertSchemeService.rejectOrganizerSchemeUrl(request.salesSchemeUrl(), concert.getSalesSchemeUrl());
            concertSchemeService.detachIfSchemeUrlChanged(concert, request.salesSchemeUrl());
            concert.setSalesSchemeUrl(request.salesSchemeUrl());
        }
        if (request.simpleMode() != null) concert.setSimpleMode(request.simpleMode());
        if (request.telegramManagerChatIds() != null) concert.setTelegramManagerChatIds(request.telegramManagerChatIds());
        if (request.published() != null) concert.setPublished(request.published());

        concert = concertRepository.save(concert);
        concertSessionService.syncDefaultFromConcert(concert);
        return toDto(concert);
    }

    @Transactional
    public void deleteConcert(Long id) {
        concertAccess.assertCanManage(id);
        Concert concert = concertRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        Set<Long> seatIds = seatRepository.findAllByConcertId(id).stream()
                .map(Seat::getId)
                .collect(Collectors.toSet());
        checkinLogRepository.deleteByConcertId(id);
        ticketRepository.deleteByConcertId(id);
        reservationRepository.deleteSeatLinksByConcertId(id);
        reservationRepository.deleteByConcertId(id);
        buyerMailingRecipientRepository.deleteByConcertId(id);
        buyerMailingRepository.deleteByConcertId(id);
        concertRepository.delete(concert);
        concertRepository.flush();
        if (!seatIds.isEmpty()) {
            seatHoldService.release(seatIds);
        }
    }

    private ConcertDto toDto(Concert concert) {
        // Вычисляем минимальную цену билетов из всех мест с категориями
        List<Seat> seats = seatRepository.findAllByConcertId(concert.getId());
        Integer minPriceCents = seats.stream()
                .filter(seat -> seat.getCategory() != null) // Игнорируем места без категории
                .map(seat -> {
                    // Используем ту же логику, что и в SeatMapper
                    return seat.getPriceOverrideCents() != null
                            ? seat.getPriceOverrideCents()
                            : seat.getCategory().getPriceCents();
                })
                .min(Integer::compareTo)
                .orElse(null); // null если нет мест с категориями

        return new ConcertDto(
                concert.getId(),
                concert.getTitle(),
                concert.getSlug(),
                concert.getDescription(),
                concert.getConcertDate(),
                concert.getEventStartTime(),
                concert.getGuestStartTime(),
                concert.getVenue(),
                concert.getCity(),
                concert.getVenueLat(),
                concert.getVenueLon(),
                concert.getCurrency(),
                concert.getAgeRestriction(),
                concert.getEventType(),
                concert.getPosterUrl(),
                concert.getSalesSchemeUrl(),
                minPriceCents,
                concert.isSimpleMode(),
                concert.getTelegramManagerChatIds(),
                concert.isPublished(),
                concert.getSchemeId(),
                concert.getSchemeVersion(),
                concert.getVenueId()
        );
    }

    @Transactional(readOnly = true)
    public List<SeatDto> listSeats(Long concertId) {
        return listSeats(concertId, null);
    }

    @Transactional(readOnly = true)
    public List<SeatDto> listSeats(Long concertId, Long sessionId) {
        List<Seat> seats = concertSessionService.seatsOf(concertId, sessionId, true);
        Instant now = Instant.now();
        List<Long> heldIds = seats.stream()
                .filter(seat -> seat.getStatus() == SeatStatus.HELD)
                .map(Seat::getId)
                .toList();
        Map<Long, Instant> selectionExpiry = heldIds.isEmpty()
                ? Map.of()
                : selectionHoldRepository.findBySeatIdIn(heldIds).stream()
                .filter(hold -> hold.getExpiresAt() != null && hold.getExpiresAt().isAfter(now))
                .collect(Collectors.toMap(SeatSelectionHold::getSeatId, SeatSelectionHold::getExpiresAt, (left, right) -> left));
        return seats.stream()
                .sorted(Comparator.comparingInt(Seat::getTableNumber).thenComparingInt(Seat::getChairNumber))
                .map(seat -> {
            Instant holdExpiresAt = null;
            if (seat.getStatus() == SeatStatus.HELD) {
                long remaining = seatHoldService.remainingHoldSeconds(seat.getId());
                if (remaining > 0) {
                    holdExpiresAt = now.plusSeconds(remaining);
                } else {
                    holdExpiresAt = selectionExpiry.get(seat.getId());
                }
            }
            return seatMapper.toDto(seat, holdExpiresAt);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<SeatCategoryDto> listCategories(Long concertId) {
        return listCategories(concertId, null);
    }

    @Transactional(readOnly = true)
    public List<SeatCategoryDto> listCategories(Long concertId, Long sessionId) {
        List<Seat> seats = concertSessionService.seatsOf(concertId, sessionId, true);
        // Получаем уникальные категории из мест концерта
        Map<SeatCategory, Integer> categoryPrices = seats.stream()
                .filter(seat -> seat.getCategory() != null)
                .collect(Collectors.toMap(
                        Seat::getCategory,
                        seat -> seat.getPriceOverrideCents() != null
                                ? seat.getPriceOverrideCents()
                                : seat.getCategory().getPriceCents(),
                        (price1, price2) -> Math.min(price1, price2) // Берем минимальную цену если есть override
                ));

        return categoryPrices.entrySet().stream()
                .map(entry -> {
                    SeatCategory category = entry.getKey();
                    int priceCents = entry.getValue();
                    return new SeatCategoryDto(
                            category.getId(),
                            category.getName(),
                            priceCents,
                            category.getDescription(),
                            category.getColorHex()
                    );
                })
                .sorted(Comparator.comparingInt(SeatCategoryDto::priceCents))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<SeatCategoryWithAvailabilityDto> listCategoriesWithAvailability(Long concertId) {
        return listCategoriesWithAvailability(concertId, null);
    }

    @Transactional(readOnly = true)
    public List<SeatCategoryWithAvailabilityDto> listCategoriesWithAvailability(Long concertId, Long sessionId) {
        List<Seat> seats = concertSessionService.seatsOf(concertId, sessionId, true);
        Map<SeatCategory, Integer> availableByCategory = seats.stream()
                .filter(seat -> seat.getCategory() != null && seat.getStatus() == SeatStatus.AVAILABLE)
                .collect(Collectors.groupingBy(Seat::getCategory, Collectors.summingInt(s -> 1)));
        Map<SeatCategory, Integer> minPriceByCategory = seats.stream()
                .filter(seat -> seat.getCategory() != null)
                .collect(Collectors.toMap(
                        Seat::getCategory,
                        seat -> seat.getPriceOverrideCents() != null
                                ? seat.getPriceOverrideCents()
                                : seat.getCategory().getPriceCents(),
                        Math::min));
        return availableByCategory.entrySet().stream()
                .map(entry -> {
                    SeatCategory cat = entry.getKey();
                    int price = minPriceByCategory.getOrDefault(cat, cat.getPriceCents());
                    return new SeatCategoryWithAvailabilityDto(
                            cat.getId(),
                            cat.getName(),
                            price,
                            cat.getDescription(),
                            cat.getColorHex(),
                            entry.getValue()
                    );
                })
                .sorted(Comparator.comparingInt(SeatCategoryWithAvailabilityDto::priceCents))
                .collect(Collectors.toList());
    }
}

