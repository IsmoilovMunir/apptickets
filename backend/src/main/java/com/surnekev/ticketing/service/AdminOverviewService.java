package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.ReservationStatus;
import com.surnekev.ticketing.domain.SchemeRequest;
import com.surnekev.ticketing.domain.SchemeRequestStatus;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.AdminOverviewDto;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.OrganizerRepository;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.SchemeRequestRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminOverviewService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Moscow");

    private final ConcertAccess concertAccess;
    private final ConcertRepository concertRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final ReservationRepository reservationRepository;
    private final SchemeRequestRepository schemeRequestRepository;
    private final OrganizerRepository organizerRepository;

    @Transactional(readOnly = true)
    public AdminOverviewDto overview() {
        AdminUser user = concertAccess.currentUser();
        boolean staff = concertAccess.isPlatformStaff(user);
        boolean admin = user.getRoles() != null && user.getRoles().contains(AdminRole.ADMIN);
        Long organizerId = concertAccess.scopedOrganizerId();

        List<Concert> concerts = concertRepository.findAll().stream()
                .filter(concert -> organizerId == null || belongsTo(concert, organizerId))
                .toList();
        Map<Long, Concert> concertsById = new HashMap<>();
        concerts.forEach(concert -> concertsById.put(concert.getId(), concert));

        Map<Long, List<Seat>> seatsByConcert = new HashMap<>();
        Map<Long, Seat> seatsById = new HashMap<>();
        for (Seat seat : seatRepository.findAll()) {
            if (seat.getConcert() == null || !concertsById.containsKey(seat.getConcert().getId())) {
                continue;
            }
            seatsByConcert.computeIfAbsent(seat.getConcert().getId(), ignored -> new ArrayList<>()).add(seat);
            seatsById.put(seat.getId(), seat);
        }

        List<Reservation> reservations = reservationRepository.findAll().stream()
                .filter(reservation -> reservation.getConcert() != null && concertsById.containsKey(reservation.getConcert().getId()))
                .toList();
        Map<java.util.UUID, Reservation> reservationsById = new HashMap<>();
        reservations.forEach(reservation -> reservationsById.put(reservation.getId(), reservation));

        List<Ticket> tickets = ticketRepository.findAll().stream()
                .filter(ticket -> ticketConcertId(ticket, reservationsById, concertsById) != null)
                .toList();

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZONE);
        Instant startOfToday = today.atStartOfDay(ZONE).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(ZONE).toInstant();

        int soldToday = 0;
        long revenueToday = 0;
        int soldTotal = 0;
        long revenueTotal = 0;
        int pendingTickets = 0;
        Map<Long, Integer> soldByConcert = new HashMap<>();
        Map<Long, Long> revenueByConcert = new HashMap<>();
        Map<LocalDate, int[]> soldByDay = new LinkedHashMap<>();
        Map<LocalDate, Long> revenueByDay = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            soldByDay.put(day, new int[]{0});
            revenueByDay.put(day, 0L);
        }

        Map<java.util.UUID, List<Ticket>> ticketsByReservation = new HashMap<>();
        for (Ticket ticket : tickets) {
            if (ticket.getReservation() != null) {
                ticketsByReservation.computeIfAbsent(ticket.getReservation().getId(), ignored -> new ArrayList<>()).add(ticket);
            }
            if (ticket.getStatus() == TicketStatus.RESERVED) {
                pendingTickets++;
            }
            if (!isSold(ticket)) {
                continue;
            }
            long price = ticketPrice(ticket, reservationsById);
            soldTotal++;
            revenueTotal += price;
            Long concertId = ticketConcertId(ticket, reservationsById, concertsById);
            if (concertId != null) {
                soldByConcert.merge(concertId, 1, Integer::sum);
                revenueByConcert.merge(concertId, price, Long::sum);
            }
            Instant issuedAt = ticket.getIssuedAt();
            if (issuedAt != null && !issuedAt.isBefore(startOfToday) && issuedAt.isBefore(startOfTomorrow)) {
                soldToday++;
                revenueToday += price;
            }
            if (issuedAt != null) {
                LocalDate day = issuedAt.atZone(ZONE).toLocalDate();
                if (soldByDay.containsKey(day)) {
                    soldByDay.get(day)[0]++;
                    revenueByDay.merge(day, price, Long::sum);
                }
            }
        }

        List<AdminOverviewDto.OrderItem> pendingOrders = reservations.stream()
                .filter(reservation -> reservation.getStatus() == ReservationStatus.HELD
                        || reservation.getStatus() == ReservationStatus.PARTIALLY_CONFIRMED
                        || ticketsByReservation.getOrDefault(reservation.getId(), List.of()).stream()
                        .anyMatch(ticket -> ticket.getStatus() == TicketStatus.RESERVED))
                .sorted(Comparator.comparing(Reservation::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(6)
                .map(reservation -> {
                    List<Ticket> orderTickets = ticketsByReservation.getOrDefault(reservation.getId(), List.of()).stream()
                            .filter(ticket -> ticket.getStatus() == TicketStatus.RESERVED)
                            .toList();
                    int count = orderTickets.isEmpty() ? reservation.getSeats().size() : orderTickets.size();
                    long amount = orderTickets.isEmpty()
                            ? reservation.getSeats().stream().mapToLong(this::seatPrice).sum()
                            : orderTickets.stream().mapToLong(ticket -> ticketPrice(ticket, reservationsById)).sum();
                    Concert concert = reservation.getConcert();
                    return new AdminOverviewDto.OrderItem(
                            reservation.getId(),
                            reservation.getBuyerName(),
                            reservation.getBuyerPhone(),
                            concert.getId(),
                            concert.getTitle(),
                            count,
                            amount,
                            reservation.getCreatedAt(),
                            reservation.getExpiresAt(),
                            reservation.getStatus().name()
                    );
                })
                .toList();

        long pendingOrderCount = reservations.stream()
                .filter(reservation -> reservation.getStatus() == ReservationStatus.HELD
                        || reservation.getStatus() == ReservationStatus.PARTIALLY_CONFIRMED
                        || ticketsByReservation.getOrDefault(reservation.getId(), List.of()).stream()
                        .anyMatch(ticket -> ticket.getStatus() == TicketStatus.RESERVED))
                .count();

        List<Concert> upcoming = concerts.stream()
                .filter(concert -> concert.getConcertDate() == null || !concert.getConcertDate().isBefore(startOfToday))
                .sorted(Comparator.comparing(Concert::getConcertDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<AdminOverviewDto.EventItem> upcomingEvents = upcoming.stream()
                .limit(6)
                .map(concert -> eventItem(concert, seatsByConcert, soldByConcert, revenueByConcert))
                .toList();

        List<SchemeRequest> requests;
        if (staff) {
            requests = schemeRequestRepository.findAllByOrderByCreatedAtDesc();
        } else if (user.getOrganizer() != null) {
            requests = schemeRequestRepository.findByOrganizerIdOrderByCreatedAtDesc(user.getOrganizer().getId());
        } else {
            requests = schemeRequestRepository.findByCreatedByOrderByCreatedAtDesc(user.getUsername());
        }
        int newSchemeRequests = (int) requests.stream().filter(request -> request.getStatus() == SchemeRequestStatus.NEW).count();
        List<AdminOverviewDto.RequestItem> schemeRequests = requests.stream()
                .sorted(Comparator.comparing((SchemeRequest request) -> request.getStatus() == SchemeRequestStatus.NEW ? 0 : 1)
                        .thenComparing(SchemeRequest::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(request -> new AdminOverviewDto.RequestItem(
                        request.getId(),
                        request.getTitle(),
                        request.getStatus().name(),
                        request.getOrganizer() == null ? request.getCreatedBy() : request.getOrganizer().getName(),
                        request.getAdminComment(),
                        request.getScheme() == null ? null : request.getScheme().getName(),
                        request.getUpdatedAt()
                ))
                .toList();

        List<AdminOverviewDto.OrganizerItem> organizerSales = List.of();
        List<AdminOverviewDto.OrganizerItem> recentOrganizers = List.of();
        int organizerCount = 0;
        if (admin) {
            List<Organizer> organizers = organizerRepository.findAll();
            organizerCount = organizers.size();
            List<AdminOverviewDto.OrganizerItem> items = organizers.stream().map(organizer -> {
                List<Concert> owned = concerts.stream().filter(concert -> belongsTo(concert, organizer.getId())).toList();
                int sold = owned.stream().mapToInt(concert -> soldByConcert.getOrDefault(concert.getId(), 0)).sum();
                long revenue = owned.stream().mapToLong(concert -> revenueByConcert.getOrDefault(concert.getId(), 0L)).sum();
                return new AdminOverviewDto.OrganizerItem(
                        organizer.getId(),
                        organizer.getName(),
                        organizer.isEnabled(),
                        organizer.getCreatedAt(),
                        owned.size(),
                        sold,
                        revenue
                );
            }).toList();
            organizerSales = items.stream()
                    .sorted(Comparator.comparingLong(AdminOverviewDto.OrganizerItem::revenueCents).reversed())
                    .limit(6)
                    .toList();
            recentOrganizers = items.stream()
                    .sorted(Comparator.comparing(AdminOverviewDto.OrganizerItem::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(5)
                    .toList();
        }

        List<AdminOverviewDto.DaySales> salesByDay = soldByDay.entrySet().stream()
                .map(entry -> new AdminOverviewDto.DaySales(entry.getKey(), entry.getValue()[0], revenueByDay.getOrDefault(entry.getKey(), 0L)))
                .toList();

        AdminOverviewDto.Summary summary = new AdminOverviewDto.Summary(
                soldToday,
                revenueToday,
                soldTotal,
                revenueTotal,
                (int) pendingOrderCount,
                pendingTickets,
                upcoming.size(),
                newSchemeRequests,
                organizerCount
        );

        return new AdminOverviewDto(
                staff,
                admin,
                summary,
                upcomingEvents,
                pendingOrders,
                schemeRequests,
                organizerSales,
                recentOrganizers,
                salesByDay
        );
    }

    private AdminOverviewDto.EventItem eventItem(
            Concert concert,
            Map<Long, List<Seat>> seatsByConcert,
            Map<Long, Integer> soldByConcert,
            Map<Long, Long> revenueByConcert
    ) {
        List<Seat> seats = seatsByConcert.getOrDefault(concert.getId(), List.of());
        int capacity = (int) seats.stream().filter(seat -> seat.getStatus() != SeatStatus.BLOCKED).count();
        int held = (int) seats.stream().filter(seat -> seat.getStatus() == SeatStatus.HELD).count();
        return new AdminOverviewDto.EventItem(
                concert.getId(),
                concert.getTitle(),
                concert.getSlug(),
                concert.getConcertDate(),
                concert.getVenue(),
                concert.getPosterUrl(),
                concert.isPublished(),
                concert.getOrganizer() == null ? null : concert.getOrganizer().getName(),
                capacity,
                soldByConcert.getOrDefault(concert.getId(), 0),
                held,
                revenueByConcert.getOrDefault(concert.getId(), 0L)
        );
    }

    private boolean belongsTo(Concert concert, Long organizerId) {
        return concert.getOrganizer() != null && Objects.equals(concert.getOrganizer().getId(), organizerId);
    }

    private boolean isSold(Ticket ticket) {
        return ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED;
    }

    private Long ticketConcertId(Ticket ticket, Map<java.util.UUID, Reservation> reservations, Map<Long, Concert> concerts) {
        if (ticket.getSeat() != null && ticket.getSeat().getConcert() != null
                && concerts.containsKey(ticket.getSeat().getConcert().getId())) {
            return ticket.getSeat().getConcert().getId();
        }
        if (ticket.getReservation() != null) {
            Reservation reservation = reservations.get(ticket.getReservation().getId());
            if (reservation != null && reservation.getConcert() != null) {
                return reservation.getConcert().getId();
            }
        }
        return null;
    }

    private long ticketPrice(Ticket ticket, Map<java.util.UUID, Reservation> reservations) {
        if (ticket.getSeat() != null) {
            return seatPrice(ticket.getSeat());
        }
        if (ticket.getReservation() != null) {
            Reservation reservation = reservations.get(ticket.getReservation().getId());
            if (reservation != null) {
                Set<Seat> seats = reservation.getSeats();
                long count = Math.max(1, ticketRepository.countByReservationId(reservation.getId()));
                if (seats != null && !seats.isEmpty()) {
                    return seats.stream().mapToLong(this::seatPrice).sum() / count;
                }
            }
        }
        return 0;
    }

    private long seatPrice(Seat seat) {
        if (seat.getPriceOverrideCents() != null) {
            return seat.getPriceOverrideCents();
        }
        return seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
    }
}
