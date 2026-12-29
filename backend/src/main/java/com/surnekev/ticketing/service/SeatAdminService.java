package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.ActionKind;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.AddCategorySeatsRequest;
import com.surnekev.ticketing.dto.AssignSeatCategoryRequest;
import com.surnekev.ticketing.dto.BulkCreateSeatsRequest;
import com.surnekev.ticketing.dto.CreateSeatCategoryRequest;
import com.surnekev.ticketing.dto.SeatCategoryDto;
import com.surnekev.ticketing.dto.SeatCategoryUpdateRequest;
import com.surnekev.ticketing.dto.SeatPriceOverrideRequest;
import com.surnekev.ticketing.dto.RestaurantTablesRequest;
import com.surnekev.ticketing.dto.SeatTableAssignmentDto;
import com.surnekev.ticketing.dto.SimpleCreateSeatsRequest;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.SeatCategoryRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import jakarta.persistence.CacheRetrieveMode;
import jakarta.persistence.CacheStoreMode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeatAdminService {

    private final SeatCategoryRepository seatCategoryRepository;
    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final ConcertRepository concertRepository;
    private final EntityManager entityManager;
    private final ConcertAccess concertAccess;
    private final ConcertSessionService concertSessionService;
    private final ActionLogService actionLogService;

    @Transactional(readOnly = true)
    public List<SeatCategoryDto> listCategories() {
        return seatCategoryRepository.findAll().stream()
                .sorted(Comparator.comparingInt(SeatCategory::getPriceCents)
                        .thenComparing(SeatCategory::getName))
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public SeatCategoryDto createCategory(CreateSeatCategoryRequest request) {
        // Проверяем, что категория с таким именем не существует
        if (seatCategoryRepository.findByNameIgnoreCase(request.name()).isPresent()) {
            throw new IllegalArgumentException("Category with name '" + request.name() + "' already exists");
        }
        SeatCategory category = SeatCategory.builder()
                .name(request.name())
                .priceCents(request.priceCents())
                .description(request.description())
                .colorHex(request.colorHex() != null ? request.colorHex().toUpperCase() : null)
                .build();
        SeatCategory saved = seatCategoryRepository.save(category);
        seatCategoryRepository.flush();
        entityManager.detach(saved);
        SeatCategory created = seatCategoryRepository.findById(saved.getId())
                .orElseThrow(() -> new IllegalStateException("Category not found after creation"));
        return toDto(created);
    }

    @Transactional
    public SeatCategoryDto updateCategory(Long id, SeatCategoryUpdateRequest request) {
        SeatCategory category = seatCategoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found"));
        int previousPrice = category.getPriceCents();
        String previousName = category.getName();
        category.setName(request.name());
        if (request.priceCents() != null) {
            category.setPriceCents(request.priceCents());
        }
        category.setDescription(request.description());
        if (request.colorHex() != null) {
            category.setColorHex(request.colorHex().toUpperCase());
        }
        seatCategoryRepository.save(category);
        // Принудительно сохраняем изменения в БД
        seatCategoryRepository.flush();
        // Очищаем кэш EntityManager для этой сущности, чтобы гарантировать свежие данные при следующем запросе
        entityManager.detach(category);
        // Перезагружаем категорию из БД, чтобы получить актуальные данные
        SeatCategory updatedCategory = seatCategoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found after update"));
        if (request.priceCents() != null && request.priceCents() != previousPrice) {
            actionLogService.record(
                    actionLogService.currentActor(),
                    ActionKind.PRICE_CHANGE,
                    null,
                    "category",
                    String.valueOf(id),
                    "Цена категории «" + previousName + "»: " + money(previousPrice) + " → " + money(updatedCategory.getPriceCents())
            );
        }
        return toDto(updatedCategory);
    }

    @Transactional(readOnly = true)
    public List<SeatTableAssignmentDto> listTableAssignments(Long concertId) {
        Long resolvedConcertId = resolveConcertId(concertId);
        // Очищаем контекст persistence, чтобы избежать устаревших данных категорий/мест
        entityManager.clear();
        List<Seat> seats = sessionSeats(resolvedConcertId, null);
        Map<Integer, List<Seat>> grouped = seats.stream()
                .collect(Collectors.groupingBy(Seat::getTableNumber, Collectors.toCollection(ArrayList::new)));
        return grouped.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> buildAssignment(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Transactional
    public void assignCategoryToTables(AssignSeatCategoryRequest request) {
        Long concertId = resolveConcertId(request.concertId());
        SeatCategory category = seatCategoryRepository.findById(request.seatCategoryId())
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found"));
        List<Seat> seats = sessionSeats(concertId, request.sessionId()).stream()
                .filter(seat -> request.tableNumbers().contains(seat.getTableNumber()))
                .toList();
        if (seats.isEmpty()) {
            throw new IllegalArgumentException("No seats found for provided tables");
        }
        seats.forEach(seat -> {
            seat.setCategory(category);
            seat.setPriceOverrideCents(null);
        });
        seatRepository.saveAll(seats);
        Concert concert = concertRepository.findById(concertId).orElse(null);
        actionLogService.record(
                actionLogService.currentActor(),
                ActionKind.PRICE_CHANGE,
                concert,
                "tables",
                request.tableNumbers().stream().map(String::valueOf).collect(Collectors.joining(",")),
                "Столам назначена категория «" + category.getName() + "» (" + money(category.getPriceCents()) + "), мест: " + seats.size()
        );
    }

    @Transactional
    public void applyPriceOverride(SeatPriceOverrideRequest request) {
        if (request.priceCents() != null && request.priceCents() < 0) {
            throw new IllegalArgumentException("Price must be greater or equal to zero");
        }

        List<Seat> seats;
        if (request.seatId() != null) {
            // Переопределение цены для конкретного места
            Seat seat = seatRepository.findById(request.seatId())
                    .orElseThrow(() -> new IllegalArgumentException("Seat not found"));
            guardSeat(seat);
            seat.setPriceOverrideCents(request.priceCents());
            seats = List.of(seat);
        } else {
            // Переопределение цены для стола/места
            Long concertId = resolveConcertId(request.concertId());
            List<Seat> sessionSeats = sessionSeats(concertId, request.sessionId());
        if (request.chairNumber() != null) {
            Seat seat = sessionSeats.stream()
                    .filter(item -> item.getTableNumber() == request.tableNumber() && item.getChairNumber() == request.chairNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Seat not found for provided coordinates"));
            seats = List.of(seat);
        } else {
            seats = sessionSeats.stream()
                    .filter(item -> item.getTableNumber() == request.tableNumber())
                    .toList();
        }
        if (seats.isEmpty()) {
            throw new IllegalArgumentException("No seats found for provided table");
        }
        seats.forEach(seat -> seat.setPriceOverrideCents(request.priceCents()));
        }
        seatRepository.saveAll(seats);
        Seat first = seats.get(0);
        String place = seats.size() == 1
                ? "место " + first.getTableNumber() + "-" + first.getChairNumber()
                : "стол " + first.getTableNumber() + ", мест: " + seats.size();
        String price = request.priceCents() == null ? "по категории" : money(request.priceCents());
        actionLogService.record(
                actionLogService.currentActor(),
                ActionKind.PRICE_CHANGE,
                first.getConcert(),
                "seat",
                String.valueOf(first.getId()),
                "Цена для " + place + ": " + price
        );
    }

    @Transactional
    public int bulkCreateSeats(BulkCreateSeatsRequest request) {
        concertAccess.assertCanManage(request.concertId());
        Concert concert = concertRepository.findById(request.concertId())
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        SeatCategory category = seatCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found"));

        // Удаляем существующие места для этого концерта, если они есть
        var session = concertSessionService.require(concert, request.sessionId());
        List<Seat> existingSeats = concertSessionService.seatsOf(request.concertId(), session.getId(), false);
        if (existingSeats.stream().anyMatch(seat -> seat.getStatus() == SeatStatus.SOLD)
                || (!existingSeats.isEmpty()
                && ticketRepository.countActiveBySeatIds(existingSeats.stream().map(Seat::getId).toList()) > 0)) {
            throw new IllegalStateException("По местам мероприятия есть проданные билеты, заменить места нельзя");
        }
        if (!existingSeats.isEmpty()) {
            List<Long> seatIds = existingSeats.stream().map(Seat::getId).toList();
            seatRepository.deleteReservationSeatsBySeatIds(seatIds);
            seatRepository.deleteAll(existingSeats);
            seatRepository.flush();
        }

        List<Seat> newSeats = new ArrayList<>();
        for (BulkCreateSeatsRequest.TableSeatsConfig tableConfig : request.tables()) {
            for (int chair = 1; chair <= tableConfig.chairsCount(); chair++) {
                Seat seat = Seat.builder()
                        .concert(concert)
                        .session(session)
                        .tableNumber(tableConfig.tableNumber())
                        .chairNumber(chair)
                        .category(category)
                        .status(SeatStatus.AVAILABLE)
                        .build();
                newSeats.add(seat);
            }
        }

        seatRepository.saveAll(newSeats);
        return newSeats.size();
    }

    @Transactional
    public int simpleCreateSeats(SimpleCreateSeatsRequest request) {
        concertAccess.assertCanManage(request.concertId());
        Concert concert = concertRepository.findById(request.concertId())
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));

        var session = concertSessionService.require(concert, request.sessionId());
        List<Seat> existingSeats = concertSessionService.seatsOf(request.concertId(), session.getId(), false);
        if (!existingSeats.isEmpty()) {
            List<Long> seatIds = existingSeats.stream().map(Seat::getId).toList();
            seatRepository.deleteReservationSeatsBySeatIds(seatIds);
            seatRepository.deleteAll(existingSeats);
            seatRepository.flush();
        }

        List<Seat> newSeats = new ArrayList<>();
        int tableIndex = 0;
        for (SimpleCreateSeatsRequest.CategoryQuantityItem item : request.categories()) {
            SeatCategory category = seatCategoryRepository.findById(item.categoryId())
                    .orElseThrow(() -> new IllegalArgumentException("Seat category not found: " + item.categoryId()));
            for (int chair = 1; chair <= item.quantity(); chair++) {
                Seat seat = Seat.builder()
                        .concert(concert)
                        .session(session)
                        .tableNumber(tableIndex)
                        .chairNumber(chair)
                        .category(category)
                        .status(SeatStatus.AVAILABLE)
                        .build();
                newSeats.add(seat);
            }
            tableIndex++;
        }

        seatRepository.saveAll(newSeats);
        return newSeats.size();
    }

    /**
     * Add seats for a single category without removing existing seats.
     */
    @Transactional
    public int addCategorySeats(AddCategorySeatsRequest request) {
        concertAccess.assertCanManage(request.concertId());
        Concert concert = concertRepository.findById(request.concertId())
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        SeatCategory category = seatCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found"));

        var session = concertSessionService.require(concert, request.sessionId());
        List<Seat> existingSeats = concertSessionService.seatsOf(request.concertId(), session.getId(), false);
        if (concert.isTableSeating()) {
            return appendRestaurantChairs(concert, session, category, existingSeats, request.quantity());
        }

        // Find max tableNumber used for this category to avoid duplicates
        int maxTableNumber = existingSeats.stream()
                .mapToInt(Seat::getTableNumber)
                .max()
                .orElse(-1);

        // Use next table number for new category
        int tableNumber = maxTableNumber + 1;

        List<Seat> newSeats = new ArrayList<>();
        for (int chair = 1; chair <= request.quantity(); chair++) {
            Seat seat = Seat.builder()
                    .concert(concert)
                    .session(session)
                    .tableNumber(tableNumber)
                    .chairNumber(chair)
                    .category(category)
                    .status(SeatStatus.AVAILABLE)
                    .build();
            newSeats.add(seat);
        }

        seatRepository.saveAll(newSeats);
        return newSeats.size();
    }

    /**
     * Continue an existing restaurant layout: fill the last table, then open the next ones.
     * Chairs per table are taken from the fullest table already saved (for example 11).
     */
    private int appendRestaurantChairs(Concert concert, com.surnekev.ticketing.domain.ConcertSession session, SeatCategory category, List<Seat> existingSeats, int quantity) {
        int chairsPerTable = existingSeats.stream()
                .filter(seat -> seat.getTableNumber() > 0)
                .mapToInt(Seat::getChairNumber)
                .max()
                .orElse(11);
        int lastTable = existingSeats.stream()
                .mapToInt(Seat::getTableNumber)
                .filter(table -> table > 0)
                .max()
                .orElse(0);
        int chairsOnLastTable = existingSeats.stream()
                .filter(seat -> seat.getTableNumber() == lastTable)
                .mapToInt(Seat::getChairNumber)
                .max()
                .orElse(0);

        List<Seat> newSeats = new ArrayList<>();
        int remaining = quantity;
        int table = lastTable == 0 ? 1 : lastTable;
        int nextChair = chairsOnLastTable + 1;
        if (lastTable == 0 || nextChair > chairsPerTable) {
            table = lastTable + 1;
            nextChair = 1;
        }
        while (remaining > 0) {
            newSeats.add(Seat.builder()
                    .concert(concert)
                    .session(session)
                    .tableNumber(table)
                    .chairNumber(nextChair)
                    .category(category)
                    .status(SeatStatus.AVAILABLE)
                    .build());
            remaining--;
            nextChair++;
            if (nextChair > chairsPerTable) {
                table++;
                nextChair = 1;
            }
        }
        seatRepository.saveAll(newSeats);
        return newSeats.size();
    }

    /**
     * Append restaurant tables without removing seats that already exist.
     * 50 tables × 11 chairs becomes table 1 seat 1 … table 50 seat 11.
     * The next call continues at table 51.
     */
    @Transactional
    public RestaurantTablesCreated addRestaurantTables(RestaurantTablesRequest request) {
        concertAccess.assertCanManage(request.concertId());
        Concert concert = concertRepository.findById(request.concertId())
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        if (!concert.isSimpleMode()) {
            throw new IllegalArgumentException("Столы добавляются только в простом режиме");
        }
        SeatCategory category = seatCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new IllegalArgumentException("Seat category not found"));

        int total = request.tablesCount() * request.chairsPerTable();
        if (total > 5000) {
            throw new IllegalArgumentException("За один раз можно добавить не больше 5000 мест");
        }

        var session = concertSessionService.require(concert, request.sessionId());
        int firstTable = concertSessionService.seatsOf(request.concertId(), session.getId(), false).stream()
                .mapToInt(Seat::getTableNumber)
                .filter(table -> table > 0)
                .max()
                .orElse(0) + 1;

        List<Seat> newSeats = new ArrayList<>();
        for (int table = firstTable; table < firstTable + request.tablesCount(); table++) {
            for (int chair = 1; chair <= request.chairsPerTable(); chair++) {
                newSeats.add(Seat.builder()
                        .concert(concert)
                        .session(session)
                        .tableNumber(table)
                        .chairNumber(chair)
                        .category(category)
                        .status(SeatStatus.AVAILABLE)
                        .build());
            }
        }

        concert.setTableSeating(true);
        concertRepository.save(concert);
        seatRepository.saveAll(newSeats);
        int lastTable = firstTable + request.tablesCount() - 1;
        return new RestaurantTablesCreated(newSeats.size(), firstTable, lastTable, request.chairsPerTable());
    }

    public record RestaurantTablesCreated(int created, int firstTable, int lastTable, int chairsPerTable) {
    }

    private SeatTableAssignmentDto buildAssignment(int tableNumber, List<Seat> seats) {
        SeatCategory categoryFromSeat = seats.getFirst().getCategory();
        // Всегда перезагружаем категорию из БД через JPQL запрос, чтобы гарантировать актуальные данные
        // Это критично для получения обновленной цены после изменения категории
        // Используем подсказки для обхода кэша Hibernate
        TypedQuery<SeatCategory> query = entityManager.createQuery(
                "SELECT c FROM SeatCategory c WHERE c.id = :id", SeatCategory.class);
        query.setParameter("id", categoryFromSeat.getId());
        query.setHint("jakarta.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        query.setHint("jakarta.persistence.cache.storeMode", CacheStoreMode.BYPASS);
        SeatCategory category = query.getSingleResult();
        boolean hasOverrides = seats.stream().anyMatch(seat -> seat.getPriceOverrideCents() != null);
        Integer overrideValue = null;
        if (hasOverrides) {
            var overrides = seats.stream()
                    .map(Seat::getPriceOverrideCents)
                    .filter(value -> value != null)
                    .collect(Collectors.toSet());
            boolean allSeatsOverridden = seats.stream().allMatch(seat -> seat.getPriceOverrideCents() != null);
            if (allSeatsOverridden && overrides.size() == 1) {
                overrideValue = overrides.iterator().next();
            }
        }
        return new SeatTableAssignmentDto(
                tableNumber,
                category.getId(),
                category.getName(),
                category.getPriceCents(),
                hasOverrides,
                overrideValue,
                category.getColorHex()
        );
    }

    private String money(int cents) {
        return Math.round(cents / 100.0) + " ₽";
    }

    private SeatCategoryDto toDto(SeatCategory category) {
        return new SeatCategoryDto(
                category.getId(),
                category.getName(),
                category.getPriceCents(),
                category.getDescription(),
                category.getColorHex()
        );
    }

    @Transactional
    public void blockSeat(Long seatId) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new IllegalArgumentException("Seat not found"));
        guardSeat(seat);
        if (seat.getStatus() == SeatStatus.SOLD) {
            throw new IllegalStateException("Cannot block a sold seat");
        }
        seat.setStatus(SeatStatus.BLOCKED);
        seat.setBlockedReason("Blocked by admin");
        seatRepository.save(seat);
    }

    @Transactional
    public void unblockSeat(Long seatId) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new IllegalArgumentException("Seat not found"));
        guardSeat(seat);
        if (seat.getStatus() != SeatStatus.BLOCKED) {
            throw new IllegalStateException("Seat is not blocked");
        }
        seat.setStatus(SeatStatus.AVAILABLE);
        seat.setBlockedReason(null);
        seatRepository.save(seat);
    }

    @Transactional
    public void deleteSeat(Long seatId) {
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new IllegalArgumentException("Место не найдено"));
        guardSeat(seat);
        if (seat.getStatus() == SeatStatus.SOLD) {
            throw new IllegalArgumentException("Нельзя удалить проданное место");
        }
        if (seat.getStatus() == SeatStatus.HELD) {
            throw new IllegalArgumentException("Нельзя удалить место: оно удерживается в заказе");
        }
        ticketRepository.detachCancelledFromSeat(seatId);
        if (ticketRepository.existsBySeat_Id(seatId)) {
            throw new IllegalArgumentException("Нельзя удалить место: на него оформлен билет");
        }
        seatRepository.deleteReservationSeatsBySeatId(seatId);
        seatRepository.delete(seat);
    }

    private void guardSeat(Seat seat) {
        if (seat.getConcert() != null) {
            concertAccess.assertCanManage(seat.getConcert().getId());
        }
    }

    private List<Seat> sessionSeats(Long concertId, Long sessionId) {
        var session = concertSessionService.lookup(concertId, sessionId, false);
        return session == null
                ? seatRepository.findAllByConcertId(concertId)
                : seatRepository.findAllBySessionId(session.getId());
    }

    private Long resolveConcertId(Long concertId) {
        if (concertId != null) {
            concertAccess.assertCanManage(concertId);
            return concertId;
        }
        Long organizerId = concertAccess.scopedOrganizerId();
        if (organizerId != null) {
            return concertRepository.findFirstByOrganizerIdOrderByConcertDateAsc(organizerId)
                    .map(Concert::getId)
                    .orElseThrow(() -> new IllegalArgumentException("Сначала создайте мероприятие"));
        }
        return concertRepository.findFirstByOrderByConcertDateAsc()
                .map(Concert::getId)
                .orElseThrow(() -> new IllegalStateException("No concerts configured"));
    }
}

