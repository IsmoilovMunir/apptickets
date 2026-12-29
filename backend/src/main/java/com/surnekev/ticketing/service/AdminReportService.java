package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.TicketStatus;
import com.surnekev.ticketing.dto.AdminReportDto;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AdminReportService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private final ConcertAccess concertAccess;
    private final ConcertRepository concertRepository;
    private final TicketRepository ticketRepository;

    @Transactional(readOnly = true)
    public AdminReportDto report(LocalDate from, LocalDate to, Long concertId, Long organizerId, String zone) {
        ReportData data = collect(from, to, concertId, organizerId, zone);
        return data.toDto();
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(LocalDate from, LocalDate to, Long concertId, Long organizerId, String zone) {
        ReportData data = collect(from, to, concertId, organizerId, zone);
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("Дата;Мероприятие;Организатор;Зона;Покупатель;Телефон;Статус;Цена, ₽;Билет\n");
        for (Ticket ticket : data.tickets) {
            Concert concert = data.concertOf(ticket);
            csv.append(csvCell(dayOf(ticket))).append(';')
                    .append(csvCell(concert == null ? "" : concert.getTitle())).append(';')
                    .append(csvCell(organizerName(concert))).append(';')
                    .append(csvCell(zoneOf(ticket))).append(';')
                    .append(csvCell(ticket.getBuyerName())).append(';')
                    .append(csvCell(ticket.getBuyerPhone())).append(';')
                    .append(csvCell(statusLabel(ticket.getStatus()))).append(';')
                    .append(priceOf(ticket) / 100).append(';')
                    .append(csvCell(ticket.getId() == null ? "" : ticket.getId().toString()))
                    .append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private ReportData collect(LocalDate from, LocalDate to, Long concertId, Long organizerId, String zone) {
        AdminUser user = concertAccess.currentUser();
        boolean staff = concertAccess.isPlatformStaff(user);
        boolean admin = user.getRoles() != null && user.getRoles().contains(AdminRole.ADMIN);
        Long scopedOrganizerId = concertAccess.scopedOrganizerId();
        Long organizerFilter = scopedOrganizerId != null ? scopedOrganizerId : organizerId;

        List<Concert> concerts = concertRepository.findAll().stream()
                .filter(concert -> scopedOrganizerId == null || belongsTo(concert, scopedOrganizerId))
                .toList();
        Map<Long, Concert> concertsById = new LinkedHashMap<>();
        concerts.forEach(concert -> concertsById.put(concert.getId(), concert));

        Instant start = from == null ? null : from.atStartOfDay(ZONE).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant();
        String zoneFilter = zone == null || zone.isBlank() ? null : zone.trim();

        List<Ticket> scoped = new ArrayList<>();
        for (Ticket ticket : ticketRepository.findAll()) {
            Concert concert = concertOf(ticket);
            if (concert == null || !concertsById.containsKey(concert.getId())) {
                continue;
            }
            if (ticket.getStatus() == TicketStatus.RESERVED) {
                continue;
            }
            if (!inPeriod(ticket.getIssuedAt(), start, end)) {
                continue;
            }
            scoped.add(ticket);
        }

        List<AdminReportDto.Option> eventOptions = concerts.stream()
                .sorted(Comparator.comparing(Concert::getTitle, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(concert -> new AdminReportDto.Option(concert.getId(), concert.getTitle()))
                .toList();
        Map<Long, String> organizerOptions = new LinkedHashMap<>();
        if (admin || staff) {
            concerts.stream()
                    .map(Concert::getOrganizer)
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(Organizer::getName, Comparator.nullsLast(String::compareToIgnoreCase)))
                    .forEach(organizer -> organizerOptions.putIfAbsent(organizer.getId(), organizer.getName()));
        }
        List<String> zoneOptions = scoped.stream()
                .map(this::zoneOf)
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();

        List<Ticket> filtered = scoped.stream()
                .filter(ticket -> {
                    Concert concert = concertOf(ticket);
                    if (concertId != null && (concert == null || !concertId.equals(concert.getId()))) {
                        return false;
                    }
                    if (organizerFilter != null && (concert == null || !belongsTo(concert, organizerFilter))) {
                        return false;
                    }
                    return zoneFilter == null || zoneFilter.equals(zoneOf(ticket));
                })
                .sorted(Comparator.comparing(Ticket::getIssuedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        return new ReportData(filtered, concertsById, eventOptions, organizerOptions, zoneOptions, from, to);
    }

    private boolean inPeriod(Instant issuedAt, Instant start, Instant end) {
        if (issuedAt == null) {
            return start == null && end == null;
        }
        if (start != null && issuedAt.isBefore(start)) {
            return false;
        }
        return end == null || issuedAt.isBefore(end);
    }

    private Concert concertOf(Ticket ticket) {
        if (ticket.getSeat() != null && ticket.getSeat().getConcert() != null) {
            return ticket.getSeat().getConcert();
        }
        Reservation reservation = ticket.getReservation();
        return reservation == null ? null : reservation.getConcert();
    }

    private boolean belongsTo(Concert concert, Long organizerId) {
        return concert.getOrganizer() != null && Objects.equals(concert.getOrganizer().getId(), organizerId);
    }

    private String organizerName(Concert concert) {
        return concert == null || concert.getOrganizer() == null ? "" : concert.getOrganizer().getName();
    }

    private String zoneOf(Ticket ticket) {
        Seat seat = ticket.getSeat();
        if (seat == null) {
            return "Без зоны";
        }
        if (seat.getZoneName() != null && !seat.getZoneName().isBlank()) {
            return seat.getZoneName().trim();
        }
        if (seat.getCategory() != null && seat.getCategory().getName() != null && !seat.getCategory().getName().isBlank()) {
            return seat.getCategory().getName();
        }
        return "Без зоны";
    }

    private long priceOf(Ticket ticket) {
        Seat seat = ticket.getSeat();
        if (seat == null) {
            return 0;
        }
        if (seat.getPriceOverrideCents() != null) {
            return seat.getPriceOverrideCents();
        }
        return seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
    }

    private boolean isSold(Ticket ticket) {
        return ticket.getStatus() == TicketStatus.SOLD || ticket.getStatus() == TicketStatus.USED;
    }

    private String dayOf(Ticket ticket) {
        if (ticket.getIssuedAt() == null) {
            return "";
        }
        return DAY.format(ticket.getIssuedAt().atZone(ZONE).toLocalDate());
    }

    private boolean isRefund(Ticket ticket) {
        if (ticket.getStatus() != TicketStatus.CANCELLED) {
            return false;
        }
        Reservation reservation = ticket.getReservation();
        if (reservation == null) {
            return false;
        }
        return reservation.getPaidAt() != null
                || reservation.getPaymentStatus() == PaymentStatus.PAID
                || reservation.getPaymentStatus() == PaymentStatus.REFUNDED;
    }

    private String statusLabel(TicketStatus status) {
        return switch (status) {
            case SOLD -> "Продан";
            case USED -> "Использован";
            case CANCELLED -> "Отменён или возвращён";
            case RESERVED -> "Забронирован";
        };
    }

    private String csvCell(String value) {
        String text = value == null ? "" : value.replace("\"", "\"\"");
        return '"' + text + '"';
    }

    private final class ReportData {
        private final List<Ticket> tickets;
        private final Map<Long, Concert> concertsById;
        private final List<AdminReportDto.Option> events;
        private final Map<Long, String> organizers;
        private final List<String> zones;
        private final LocalDate from;
        private final LocalDate to;

        private ReportData(
                List<Ticket> tickets,
                Map<Long, Concert> concertsById,
                List<AdminReportDto.Option> events,
                Map<Long, String> organizers,
                List<String> zones,
                LocalDate from,
                LocalDate to
        ) {
            this.tickets = tickets;
            this.concertsById = concertsById;
            this.events = events;
            this.organizers = organizers;
            this.zones = zones;
            this.from = from;
            this.to = to;
        }

        private Concert concertOf(Ticket ticket) {
            Concert concert = AdminReportService.this.concertOf(ticket);
            if (concert == null) {
                return null;
            }
            return concertsById.getOrDefault(concert.getId(), concert);
        }

        private AdminReportDto toDto() {
            int sold = 0;
            long revenue = 0;
            int used = 0;
            int refunds = 0;
            long refundCents = 0;
            Map<LocalDate, int[]> soldByDay = new LinkedHashMap<>();
            Map<LocalDate, Long> revenueByDay = new LinkedHashMap<>();
            Map<LocalDate, Integer> refundsByDay = new LinkedHashMap<>();
            Map<Long, EventAcc> eventsAcc = new LinkedHashMap<>();
            Map<Long, OrganizerAcc> organizersAcc = new LinkedHashMap<>();
            Map<String, ZoneAcc> zonesAcc = new LinkedHashMap<>();
            List<AdminReportDto.RefundRow> refundRows = new ArrayList<>();

            LocalDate startDay = from;
            LocalDate endDay = to;
            if (startDay == null || endDay == null) {
                for (Ticket ticket : tickets) {
                    if (ticket.getIssuedAt() == null) {
                        continue;
                    }
                    LocalDate day = ticket.getIssuedAt().atZone(ZONE).toLocalDate();
                    if (startDay == null || day.isBefore(startDay)) {
                        startDay = day;
                    }
                    if (endDay == null || day.isAfter(endDay)) {
                        endDay = day;
                    }
                }
            }
            if (startDay != null && endDay != null && !endDay.isBefore(startDay) && startDay.plusDays(62).isAfter(endDay)) {
                for (LocalDate day = startDay; !day.isAfter(endDay); day = day.plusDays(1)) {
                    soldByDay.put(day, new int[]{0});
                    revenueByDay.put(day, 0L);
                    refundsByDay.put(day, 0);
                }
            }

            for (Ticket ticket : tickets) {
                Concert concert = concertOf(ticket);
                long price = priceOf(ticket);
                String zone = zoneOf(ticket);
                LocalDate day = ticket.getIssuedAt() == null ? null : ticket.getIssuedAt().atZone(ZONE).toLocalDate();
                if (day != null) {
                    soldByDay.putIfAbsent(day, new int[]{0});
                    revenueByDay.putIfAbsent(day, 0L);
                    refundsByDay.putIfAbsent(day, 0);
                }

                EventAcc eventAcc = null;
                if (concert != null) {
                    eventAcc = eventsAcc.computeIfAbsent(concert.getId(), id -> new EventAcc(concert));
                }
                ZoneAcc zoneAcc = zonesAcc.computeIfAbsent(zone, ZoneAcc::new);
                OrganizerAcc organizerAcc = null;
                if (concert != null && concert.getOrganizer() != null) {
                    Organizer organizer = concert.getOrganizer();
                    organizerAcc = organizersAcc.computeIfAbsent(organizer.getId(), id -> new OrganizerAcc(organizer));
                    if (concert.getId() != null) {
                        organizerAcc.eventIds.add(concert.getId());
                    }
                }

                if (isSold(ticket)) {
                    sold++;
                    revenue += price;
                    if (ticket.getStatus() == TicketStatus.USED) {
                        used++;
                    }
                    if (day != null) {
                        soldByDay.get(day)[0]++;
                        revenueByDay.merge(day, price, Long::sum);
                    }
                    if (eventAcc != null) {
                        eventAcc.sold++;
                        eventAcc.revenue += price;
                    }
                    zoneAcc.sold++;
                    zoneAcc.revenue += price;
                    if (organizerAcc != null) {
                        organizerAcc.sold++;
                        organizerAcc.revenue += price;
                    }
                } else if (isRefund(ticket)) {
                    refunds++;
                    refundCents += price;
                    if (day != null) {
                        refundsByDay.merge(day, 1, Integer::sum);
                    }
                    if (eventAcc != null) {
                        eventAcc.refunds++;
                        eventAcc.refundCents += price;
                    }
                    zoneAcc.refunds++;
                    zoneAcc.refundCents += price;
                    if (organizerAcc != null) {
                        organizerAcc.refunds++;
                        organizerAcc.refundCents += price;
                    }
                    refundRows.add(new AdminReportDto.RefundRow(
                            ticket.getId(),
                            ticket.getBuyerName(),
                            ticket.getBuyerPhone(),
                            concert == null ? null : concert.getId(),
                            concert == null ? null : concert.getTitle(),
                            zone,
                            price,
                            ticket.getIssuedAt() == null ? null : ticket.getIssuedAt().toString()
                    ));
                }
            }

            List<AdminReportDto.DayRow> byDay = soldByDay.keySet().stream()
                    .sorted()
                    .map(day -> new AdminReportDto.DayRow(
                            day,
                            soldByDay.get(day)[0],
                            revenueByDay.getOrDefault(day, 0L),
                            refundsByDay.getOrDefault(day, 0)
                    ))
                    .toList();

            return new AdminReportDto(
                    new AdminReportDto.Summary(sold, revenue, used, refunds, refundCents),
                    byDay,
                    eventsAcc.values().stream()
                            .sorted(Comparator.comparingLong((EventAcc item) -> item.revenue).reversed())
                            .map(EventAcc::toRow)
                            .toList(),
                    organizersAcc.values().stream()
                            .sorted(Comparator.comparingLong((OrganizerAcc item) -> item.revenue).reversed())
                            .map(OrganizerAcc::toRow)
                            .toList(),
                    zonesAcc.values().stream()
                            .sorted(Comparator.comparingLong((ZoneAcc item) -> item.revenue).reversed())
                            .map(ZoneAcc::toRow)
                            .toList(),
                    refundRows.stream().limit(50).toList(),
                    events,
                    organizers.entrySet().stream()
                            .map(entry -> new AdminReportDto.Option(entry.getKey(), entry.getValue()))
                            .toList(),
                    zones
            );
        }
    }

    private static final class EventAcc {
        private final Concert concert;
        private int sold;
        private long revenue;
        private int refunds;
        private long refundCents;

        private EventAcc(Concert concert) {
            this.concert = concert;
        }

        private AdminReportDto.EventRow toRow() {
            return new AdminReportDto.EventRow(
                    concert.getId(),
                    concert.getTitle(),
                    concert.getOrganizer() == null ? null : concert.getOrganizer().getName(),
                    sold,
                    revenue,
                    refunds,
                    refundCents
            );
        }
    }

    private static final class OrganizerAcc {
        private final Organizer organizer;
        private final java.util.Set<Long> eventIds = new java.util.HashSet<>();
        private int sold;
        private long revenue;
        private int refunds;
        private long refundCents;

        private OrganizerAcc(Organizer organizer) {
            this.organizer = organizer;
        }

        private AdminReportDto.OrganizerRow toRow() {
            return new AdminReportDto.OrganizerRow(
                    organizer.getId(),
                    organizer.getName(),
                    eventIds.size(),
                    sold,
                    revenue,
                    refunds,
                    refundCents
            );
        }
    }

    private static final class ZoneAcc {
        private final String name;
        private int sold;
        private long revenue;
        private int refunds;
        private long refundCents;

        private ZoneAcc(String name) {
            this.name = name;
        }

        private AdminReportDto.ZoneRow toRow() {
            return new AdminReportDto.ZoneRow(name, sold, revenue, refunds, refundCents);
        }
    }
}
