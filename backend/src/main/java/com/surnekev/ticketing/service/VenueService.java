package com.surnekev.ticketing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import com.surnekev.ticketing.domain.Venue;
import com.surnekev.ticketing.dto.VenueDetailDto;
import com.surnekev.ticketing.dto.VenueDto;
import com.surnekev.ticketing.dto.VenueRequest;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.HallSchemeRepository;
import com.surnekev.ticketing.repository.VenueRepository;
import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class VenueService {

    private final VenueRepository venueRepository;
    private final ConcertRepository concertRepository;
    private final HallSchemeRepository hallSchemeRepository;
    private final ConcertAccess concertAccess;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<VenueDto> list() {
        requireReader();
        Long organizerId = concertAccess.scopedOrganizerId();
        return venueRepository.findAllByOrderByNameAsc().stream()
                .map(venue -> toDto(venue, organizerId))
                .toList();
    }

    @Transactional(readOnly = true)
    public VenueDetailDto get(Long id) {
        AdminUser user = requireReader();
        Venue venue = find(id);
        Long organizerId = concertAccess.scopedOrganizerId();
        boolean staff = concertAccess.isPlatformStaff(user);
        List<Concert> events = organizerId == null
                ? concertRepository.findByVenueIdOrderByConcertDateDesc(id)
                : concertRepository.findByVenueIdAndOrganizerIdOrderByConcertDateDesc(id, organizerId);
        List<VenueDetailDto.VenueSchemeDto> schemes = hallSchemeRepository.findByVenueIdOrderByUpdatedAtDesc(id).stream()
                .filter(scheme -> staff || scheme.getStatus() == HallSchemeStatus.PUBLISHED)
                .map(this::toScheme)
                .toList();
        VenueDto base = toDto(venue, organizerId);
        return new VenueDetailDto(
                base.id(),
                base.name(),
                base.city(),
                base.address(),
                base.lat(),
                base.lon(),
                base.description(),
                base.eventsCount(),
                base.schemesCount(),
                base.createdAt(),
                base.updatedAt(),
                events.stream()
                        .map(event -> new VenueDetailDto.VenueEventDto(
                                event.getId(),
                                event.getTitle(),
                                event.getConcertDate(),
                                event.isPublished()
                        ))
                        .toList(),
                schemes
        );
    }

    @Transactional
    public VenueDto create(VenueRequest request) {
        requireStaff();
        String name = request.name().trim();
        venueRepository.findByNameIgnoreCase(name).ifPresent(existing -> {
            throw new IllegalArgumentException("Площадка с таким названием уже есть");
        });
        Instant now = Instant.now();
        Venue venue = Venue.builder()
                .name(name)
                .city(trimToNull(request.city()))
                .address(trimToNull(request.address()))
                .lat(validCoord(request.lat(), -90, 90, "Широта"))
                .lon(validCoord(request.lon(), -180, 180, "Долгота"))
                .description(trimToNull(request.description()))
                .createdAt(now)
                .updatedAt(now)
                .build();
        return toDto(venueRepository.save(venue), null);
    }

    @Transactional
    public VenueDto update(Long id, VenueRequest request) {
        requireStaff();
        Venue venue = find(id);
        String name = request.name().trim();
        venueRepository.findByNameIgnoreCase(name).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new IllegalArgumentException("Площадка с таким названием уже есть");
            }
        });
        venue.setName(name);
        venue.setCity(trimToNull(request.city()));
        venue.setAddress(trimToNull(request.address()));
        venue.setLat(validCoord(request.lat(), -90, 90, "Широта"));
        venue.setLon(validCoord(request.lon(), -180, 180, "Долгота"));
        venue.setDescription(trimToNull(request.description()));
        venue.setUpdatedAt(Instant.now());
        Venue saved = venueRepository.save(venue);
        List<Concert> events = concertRepository.findByVenueIdOrderByConcertDateDesc(id);
        events.forEach(concert -> bindConcert(concert, saved));
        concertRepository.saveAll(events);
        List<HallScheme> schemes = hallSchemeRepository.findByVenueIdOrderByUpdatedAtDesc(id);
        schemes.forEach(scheme -> bindScheme(scheme, saved));
        hallSchemeRepository.saveAll(schemes);
        return toDto(saved, null);
    }

    @Transactional
    public void delete(Long id) {
        requireStaff();
        Venue venue = find(id);
        List<Concert> events = concertRepository.findByVenueIdOrderByConcertDateDesc(id);
        events.forEach(concert -> concert.setVenueId(null));
        concertRepository.saveAll(events);
        List<HallScheme> schemes = hallSchemeRepository.findByVenueIdOrderByUpdatedAtDesc(id);
        schemes.forEach(scheme -> scheme.setVenueId(null));
        hallSchemeRepository.saveAll(schemes);
        venueRepository.delete(venue);
    }

    @Transactional(readOnly = true)
    public void bindConcert(Concert concert, Long venueId) {
        if (venueId == null || venueId <= 0) {
            concert.setVenueId(null);
            return;
        }
        bindConcert(concert, find(venueId));
    }

    public void bindConcert(Concert concert, Venue venue) {
        concert.setVenueId(venue.getId());
        concert.setVenue(venue.getName());
        concert.setCity(addressLine(venue));
        if (venue.getLat() != null) {
            concert.setVenueLat(venue.getLat());
        }
        if (venue.getLon() != null) {
            concert.setVenueLon(venue.getLon());
        }
    }

    @Transactional(readOnly = true)
    public void bindScheme(HallScheme scheme, Long venueId) {
        if (venueId == null || venueId <= 0) {
            scheme.setVenueId(null);
            return;
        }
        bindScheme(scheme, find(venueId));
    }

    public void bindScheme(HallScheme scheme, Venue venue) {
        scheme.setVenueId(venue.getId());
        scheme.setVenue(venue.getName());
        scheme.setCity(venue.getCity());
    }

    public String addressLine(Venue venue) {
        String city = trimToNull(venue.getCity());
        String address = trimToNull(venue.getAddress());
        if (city != null && address != null) {
            return city + ", " + address;
        }
        return city != null ? city : address;
    }

    private VenueDto toDto(Venue venue, Long organizerId) {
        int events = organizerId == null
                ? (int) concertRepository.countByVenueId(venue.getId())
                : (int) concertRepository.countByVenueIdAndOrganizerId(venue.getId(), organizerId);
        int schemes = (int) hallSchemeRepository.countByVenueId(venue.getId());
        return new VenueDto(
                venue.getId(),
                venue.getName(),
                venue.getCity(),
                venue.getAddress(),
                venue.getLat(),
                venue.getLon(),
                venue.getDescription(),
                events,
                schemes,
                venue.getCreatedAt(),
                venue.getUpdatedAt()
        );
    }

    private VenueDetailDto.VenueSchemeDto toScheme(HallScheme scheme) {
        int seats = 0;
        if (scheme.getLayoutJson() != null && !scheme.getLayoutJson().isBlank()) {
            try {
                SchemeMarkupAnalyzer.Report report = objectMapper.readValue(scheme.getLayoutJson(), SchemeMarkupAnalyzer.Report.class);
                seats = report.seatsCount();
            } catch (JsonProcessingException ignored) {
                seats = 0;
            }
        }
        return new VenueDetailDto.VenueSchemeDto(scheme.getId(), scheme.getName(), scheme.getStatus().name(), seats);
    }

    private Venue find(Long id) {
        return venueRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Площадка не найдена"));
    }

    private AdminUser requireReader() {
        return concertAccess.currentUser();
    }

    private void requireStaff() {
        AdminUser user = concertAccess.currentUser();
        if (!concertAccess.isPlatformStaff(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Площадки ведут сотрудники платформы");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Double validCoord(Double value, double min, double max, String label) {
        if (value == null) {
            return null;
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException(label + " указана неверно");
        }
        return value;
    }
}
