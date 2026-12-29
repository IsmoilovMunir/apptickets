package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.ActionKind;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.domain.SeatStatus;
import com.surnekev.ticketing.dto.ConcertSchemeDto;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.HallSchemeRepository;
import com.surnekev.ticketing.repository.SeatCategoryRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;
import com.surnekev.ticketing.service.scheme.SvgSanitizer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConcertSchemeService {

    private final ConcertRepository concertRepository;
    private final HallSchemeRepository hallSchemeRepository;
    private final SeatRepository seatRepository;
    private final SeatCategoryRepository seatCategoryRepository;
    private final TicketRepository ticketRepository;
    private final ConcertAccess concertAccess;
    private final com.surnekev.ticketing.mapper.SeatMapper seatMapper;
    private final SchemeMarkupAnalyzer analyzer;
    private final SvgSanitizer sanitizer;
    private final ConcertSessionService concertSessionService;
    private final ActionLogService actionLogService;

    @Value("${file.upload.directory:uploads}")
    private String uploadDir;

    @Value("${file.upload.base-url:/uploads}")
    private String baseUrl;

    @Transactional
    public ConcertSchemeDto.Assignment assign(Long concertId, Long schemeId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        HallScheme scheme = hallSchemeRepository.findById(schemeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Схема не найдена"));
        AdminUser user = concertAccess.currentUser();
        boolean staff = concertAccess.isPlatformStaff(user);
        if (scheme.getStatus() != HallSchemeStatus.PUBLISHED && !(staff && Objects.equals(concert.getSchemeId(), schemeId))) {
            throw new IllegalArgumentException("Для мероприятия можно выбрать только опубликованную схему библиотеки");
        }
        if (scheme.getSvgContent() == null || scheme.getSvgContent().isBlank()) {
            throw new IllegalArgumentException("У схемы нет SVG");
        }
        copyToConcert(concert, scheme);
        concertRepository.save(concert);
        return assignment(concert);
    }

    /** Места мероприятия для панели категорий, в том числе у скрытого с сайта мероприятия. */
    @Transactional(readOnly = true)
    public List<com.surnekev.ticketing.dto.SeatDto> listSeatsForPricing(Long concertId) {
        return listSeatsForPricing(concertId, null);
    }

    @Transactional(readOnly = true)
    public List<com.surnekev.ticketing.dto.SeatDto> listSeatsForPricing(Long concertId, Long sessionId) {
        concertAccess.assertCanManage(concertId);
        findConcert(concertId);
        List<Seat> seats = sessionId == null
                ? seatRepository.findAllByConcertId(concertId)
                : concertSessionService.seatsOf(concertId, sessionId, false);
        return seats.stream()
                .sorted(java.util.Comparator.comparingInt(Seat::getTableNumber).thenComparingInt(Seat::getChairNumber))
                .map(seat -> seatMapper.toDto(seat, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.Assignment assignment(Long concertId) {
        concertAccess.assertCanManage(concertId);
        return assignment(findConcert(concertId));
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.Layout layout(Long concertId) {
        return layout(concertId, null);
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.Layout layout(Long concertId, Long sessionId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        String svg = readConcertSvg(concert);
        SchemeMarkupAnalyzer.Report report = svg == null
                ? null
                : analyzer.analyze(svg, List.of());
        List<Seat> seats = schemeSeats(concertId, sessionId);
        HallScheme scheme = libraryScheme(concert);
        return new ConcertSchemeDto.Layout(
                concertId,
                svg != null,
                concert.getSalesSchemeUrl(),
                concert.getSchemeId(),
                scheme == null ? null : scheme.getName(),
                report,
                seats.size(),
                hasSold(seats),
                report == null ? List.of() : differences(report, seats)
        );
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.Check check(Long concertId) {
        return check(concertId, null);
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.Check check(Long concertId, Long sessionId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        return compare(concert, schemeSeats(concertId, sessionId));
    }

    @Transactional
    public ConcertSchemeDto.Created createSeatsFromScheme(Long concertId, ConcertSchemeDto.CreateSeatsRequest request) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        if (concert.isSimpleMode()) {
            throw new IllegalArgumentException("В простом режиме места создаются без схемы зала");
        }
        String svg = readConcertSvg(concert);
        if (svg == null) {
            throw new IllegalArgumentException("У мероприятия нет схемы зала. Выберите схему из библиотеки");
        }
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(svg, List.of());
        if (!report.publishable()) {
            throw new IllegalArgumentException("В разметке схемы есть ошибки: "
                    + report.errors().stream().map(SchemeMarkupAnalyzer.Issue::message).reduce((a, b) -> a + "; " + b).orElse(""));
        }
        if (request == null || request.categoryId() == null) {
            throw new IllegalArgumentException("Выберите категорию мест");
        }
        SeatCategory category = seatCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new IllegalArgumentException("Категория мест не найдена"));

        Map<Integer, TreeSet<Integer>> schemePositions = schemePositions(report, request.danceFloorCapacity());
        if (schemePositions.isEmpty()) {
            throw new IllegalArgumentException("На схеме нет мест");
        }

        var session = concertSessionService.require(concert, request == null ? null : request.sessionId());
        List<Seat> existing = schemeSeats(concertId, session.getId());
        if (!existing.isEmpty()) {
            if (hasSold(existing)) {
                throw new IllegalStateException("По местам мероприятия есть проданные билеты, заменить места нельзя");
            }
            if (!Boolean.TRUE.equals(request.replaceExisting())) {
                throw new IllegalStateException("У мероприятия уже есть места. Подтвердите замену существующих мест");
            }
            List<Long> ids = existing.stream().map(Seat::getId).toList();
            for (Long id : ids) {
                ticketRepository.detachCancelledFromSeat(id);
            }
            seatRepository.deleteReservationSeatsBySeatIds(ids);
            seatRepository.deleteAll(existing);
            seatRepository.flush();
        }

        List<Seat> created = new ArrayList<>();
        schemePositions.forEach((table, chairs) -> chairs.forEach(chair -> created.add(Seat.builder()
                .concert(concert)
                .session(session)
                .tableNumber(table)
                .chairNumber(chair)
                .category(category)
                .status(SeatStatus.AVAILABLE)
                .build())));
        seatRepository.saveAll(created);
        seatRepository.flush();
        return new ConcertSchemeDto.Created(created.size(), compare(concert, created));
    }

    /**
     * Создаёт недостающие места схемы и назначает категорию и цену каждому месту.
     * Существующие места не удаляются. Проданные и забронированные места сохраняют категорию и цену.
     */
    @Transactional
    public ConcertSchemeDto.SeatPricingSaved saveSeatPricing(Long concertId, ConcertSchemeDto.SaveSeatPricingRequest request) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        if (concert.isSimpleMode()) {
            throw new IllegalArgumentException("В простом режиме места создаются без схемы зала");
        }
        String svg = readConcertSvg(concert);
        if (svg == null) {
            throw new IllegalArgumentException("У мероприятия нет схемы зала. Выберите схему из библиотеки");
        }
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(svg, List.of());
        if (!report.publishable()) {
            throw new IllegalArgumentException("В разметке схемы есть ошибки: "
                    + report.errors().stream().map(SchemeMarkupAnalyzer.Issue::message).reduce((a, b) -> a + "; " + b).orElse(""));
        }
        if (request == null) {
            throw new IllegalArgumentException("Укажите категории мест");
        }

        Map<Integer, TreeSet<Integer>> schemePositions = schemePositions(report, request.danceFloorCapacity());
        if (schemePositions.isEmpty()) {
            throw new IllegalArgumentException("На схеме нет мест");
        }

        Map<String, ConcertSchemeDto.SeatPriceAssignment> assignments = new LinkedHashMap<>();
        if (request.seats() != null) {
            for (ConcertSchemeDto.SeatPriceAssignment assignment : request.seats()) {
                if (assignment == null) {
                    continue;
                }
                String key = assignment.tableNumber() + "-" + assignment.chairNumber();
                TreeSet<Integer> chairs = schemePositions.get(assignment.tableNumber());
                if (assignment.tableNumber() < 1 || chairs == null || !chairs.contains(assignment.chairNumber())) {
                    throw new IllegalArgumentException("Места " + assignment.tableNumber() + "-" + assignment.chairNumber()
                            + " нет на схеме");
                }
                if (assignments.put(key, assignment) != null) {
                    throw new IllegalArgumentException("Место " + key + " указано повторно");
                }
            }
        }

        Map<Long, SeatCategory> categories = new LinkedHashMap<>();
        seatCategoryRepository.findAll().forEach(category -> categories.put(category.getId(), category));
        Map<String, com.surnekev.ticketing.service.scheme.SchemeSeatZones.Location> locations =
                com.surnekev.ticketing.service.scheme.SchemeSeatZones.read(svg);
        boolean zonedScheme = com.surnekev.ticketing.service.scheme.SchemeSeatZones.hasZones(svg);
        Map<String, SeatCategory> zoneCategories = new LinkedHashMap<>();

        var session = concertSessionService.require(concert, request.sessionId());
        List<Seat> existing = schemeSeats(concertId, session.getId());
        Map<String, Seat> existingByPosition = new LinkedHashMap<>();
        for (Seat seat : existing) {
            existingByPosition.putIfAbsent(seat.getTableNumber() + "-" + seat.getChairNumber(), seat);
        }

        int created = 0;
        int updated = 0;
        int skipped = 0;
        List<Seat> changed = new ArrayList<>();

        for (Map.Entry<Integer, TreeSet<Integer>> row : schemePositions.entrySet()) {
            int table = row.getKey();
            for (Integer chair : row.getValue()) {
                Long categoryId;
                Integer override;
                if (table == 0) {
                    categoryId = request.danceFloorCategoryId();
                    override = request.danceFloorPriceOverrideCents();
                } else {
                    ConcertSchemeDto.SeatPriceAssignment assignment = assignments.get(table + "-" + chair);
                    categoryId = assignment == null || assignment.categoryId() == null || assignment.categoryId() <= 0
                            ? null : assignment.categoryId();
                    override = assignment == null ? null : assignment.priceOverrideCents();
                }
                if (override != null && override < 0) {
                    throw new IllegalArgumentException("Цена не может быть отрицательной");
                }

                com.surnekev.ticketing.service.scheme.SchemeSeatZones.Location location = locations.get(table + "-" + chair);
                String zoneName = table == 0 ? "Танцпол" : location == null ? null : location.zoneName();
                Integer displayRow = table == 0 ? 0 : location == null ? table : location.displayRow();
                if (table > 0 && zonedScheme && (zoneName == null || zoneName.isBlank())) {
                    zoneName = "Места";
                }
                boolean zoneCategory = table == 0 || (zoneName != null && !zoneName.isBlank());

                Seat seat = existingByPosition.get(table + "-" + chair);
                SeatCategory category = null;
                if (zoneCategory) {
                    String categoryName = zoneName;
                    category = zoneCategories.get(categoryName.toLowerCase(Locale.ROOT));
                    if (category == null) {
                        int defaultPrice = override == null ? 0 : override;
                        category = seatCategoryRepository.findByNameIgnoreCase(categoryName).orElse(null);
                        if (category == null) {
                            category = seatCategoryRepository.save(SeatCategory.builder()
                                    .name(categoryName)
                                    .priceCents(defaultPrice)
                                    .colorHex(zoneColor(zoneCategories.size() + (table == 0 ? 4 : 0)))
                                    .description("Зона схемы зала")
                                    .build());
                        }
                        categories.put(category.getId(), category);
                        zoneCategories.put(categoryName.toLowerCase(Locale.ROOT), category);
                    }
                    if (override == null) {
                        override = seat != null && seat.getPriceOverrideCents() != null
                                ? seat.getPriceOverrideCents()
                                : seat != null && seat.getCategory() != null && !zoneCategoryChanged(seat, category)
                                ? seat.getCategory().getPriceCents()
                                : category.getPriceCents();
                    }
                } else if (categoryId != null) {
                    category = categories.get(categoryId);
                    if (category == null) {
                        throw new IllegalArgumentException("Категория мест не найдена");
                    }
                }

                if (seat == null) {
                    if (category == null) {
                        category = categories.values().stream().findFirst()
                                .orElseThrow(() -> new IllegalArgumentException("Создайте категорию мест"));
                        if (override == null) {
                            override = category.getPriceCents();
                        }
                    }
                    changed.add(Seat.builder()
                            .concert(concert)
                            .session(session)
                            .tableNumber(table)
                            .chairNumber(chair)
                            .category(category)
                            .priceOverrideCents(override)
                            .zoneName(table == 0 ? null : zoneName)
                            .displayRowNumber(displayRow)
                            .status(SeatStatus.AVAILABLE)
                            .build());
                    created++;
                    continue;
                }

                if (category == null) {
                    category = seat.getCategory();
                }
                if (override == null) {
                    override = seat.getPriceOverrideCents();
                }
                Long currentCategory = seat.getCategory() == null ? null : seat.getCategory().getId();
                boolean samePrice = Objects.equals(currentCategory, category.getId())
                        && Objects.equals(seat.getPriceOverrideCents(), override);
                boolean sameLocation = Objects.equals(seat.getZoneName(), table == 0 ? null : zoneName)
                        && Objects.equals(seat.getDisplayRowNumber(), displayRow);
                if (samePrice && sameLocation) {
                    continue;
                }
                if (!samePrice && (seat.getStatus() == SeatStatus.SOLD || seat.getStatus() == SeatStatus.HELD)) {
                    skipped++;
                    if (!sameLocation) {
                        seat.setZoneName(table == 0 ? null : zoneName);
                        seat.setDisplayRowNumber(displayRow);
                        changed.add(seat);
                    }
                    continue;
                }
                if (!samePrice) {
                    seat.setCategory(category);
                    seat.setPriceOverrideCents(override);
                    updated++;
                }
                seat.setZoneName(table == 0 ? null : zoneName);
                seat.setDisplayRowNumber(displayRow);
                changed.add(seat);
            }
        }

        if (report.hasDanceFloor() && schemePositions.containsKey(0)) {
            int capacity = schemePositions.get(0).size();
            List<Seat> extraDanceFloor = existing.stream()
                    .filter(seat -> seat.getTableNumber() == 0 && seat.getChairNumber() > capacity)
                    .toList();
            for (Seat seat : extraDanceFloor) {
                if (seat.getStatus() == SeatStatus.SOLD || seat.getStatus() == SeatStatus.HELD) {
                    throw new IllegalStateException("Нельзя уменьшить количество мест танцпола: место "
                            + seat.getChairNumber() + " продано или забронировано");
                }
            }
            if (!extraDanceFloor.isEmpty()) {
                List<Long> ids = extraDanceFloor.stream().map(Seat::getId).toList();
                for (Long id : ids) {
                    ticketRepository.detachCancelledFromSeat(id);
                }
                seatRepository.deleteReservationSeatsBySeatIds(ids);
                seatRepository.deleteAll(extraDanceFloor);
            }
        }

        List<Seat> obsolete = existing.stream()
                .filter(seat -> {
                    TreeSet<Integer> chairs = schemePositions.get(seat.getTableNumber());
                    return chairs == null || !chairs.contains(seat.getChairNumber());
                })
                .filter(seat -> seat.getStatus() == SeatStatus.AVAILABLE || seat.getStatus() == SeatStatus.BLOCKED)
                .filter(seat -> ticketRepository.countActiveBySeatIds(List.of(seat.getId())) == 0)
                .toList();
        if (!obsolete.isEmpty()) {
            List<Long> ids = obsolete.stream().map(Seat::getId).toList();
            for (Long id : ids) {
                ticketRepository.detachCancelledFromSeat(id);
            }
            seatRepository.deleteReservationSeatsBySeatIds(ids);
            seatRepository.deleteAll(obsolete);
        }

        seatRepository.saveAll(changed);
        seatRepository.flush();
        if (created > 0 || updated > 0) {
            actionLogService.record(
                    actionLogService.currentActor(),
                    ActionKind.PRICE_CHANGE,
                    concert,
                    "concert",
                    String.valueOf(concertId),
                    "Цены схемы сохранены: создано " + created + ", изменено " + updated
                            + (skipped > 0 ? ", пропущено проданных или занятых " + skipped : "")
            );
        }
        return new ConcertSchemeDto.SeatPricingSaved(
                created,
                updated,
                skipped,
                compare(concert, schemeSeats(concertId, session.getId()))
        );
    }

    /**
     * Загрузка произвольного SVG мероприятия. Организатору она недоступна:
     * он выбирает схему из библиотеки. Файл сотрудника платформы очищается.
     */
    public String storeUploadedScheme(MultipartFile file) throws IOException {
        AdminUser user = concertAccess.currentUser();
        if (!concertAccess.isPlatformStaff(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Организатор выбирает схему из библиотеки. Загрузка своего SVG недоступна");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Файл пустой");
        }
        if (file.getSize() > SvgSanitizer.MAX_BYTES) {
            throw new IllegalArgumentException("Файл SVG больше 10 МБ");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".svg")) {
            throw new IllegalArgumentException("Можно загрузить только файл SVG");
        }
        SvgSanitizer.Result result = sanitizer.sanitize(new String(file.getBytes(), StandardCharsets.UTF_8));
        return writeSchemeFile(result.svg());
    }

    @Transactional
    public void detachIfSchemeUrlChanged(Concert concert, String requestedUrl) {
        if (requestedUrl == null) {
            return;
        }
        String current = concert.getSalesSchemeUrl() == null ? "" : concert.getSalesSchemeUrl();
        if (!requestedUrl.equals(current)) {
            concert.setSchemeId(null);
            concert.setSchemeVersion(null);
        }
    }

    public void rejectOrganizerSchemeUrl(String requestedUrl, String currentUrl) {
        if (requestedUrl == null) {
            return;
        }
        AdminUser user = concertAccess.currentUser();
        if (concertAccess.isPlatformStaff(user)) {
            return;
        }
        String current = currentUrl == null ? "" : currentUrl;
        if (!requestedUrl.isBlank() && !requestedUrl.equals(current)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Организатор выбирает схему из библиотеки");
        }
    }

    private void copyToConcert(Concert concert, HallScheme scheme) {
        String url = writeSchemeFile(scheme.getSvgContent());
        concert.setSalesSchemeUrl(url);
        concert.setSchemeId(scheme.getId());
        concert.setSchemeVersion(scheme.getVersion());
    }

    private String writeSchemeFile(String svg) {
        try {
            Path directory = uploadRoot().resolve("schemes");
            Files.createDirectories(directory);
            String filename = UUID.randomUUID() + ".svg";
            Files.writeString(directory.resolve(filename), svg, StandardCharsets.UTF_8);
            return baseUrl + "/schemes/" + filename;
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось сохранить копию схемы мероприятия");
        }
    }

    private ConcertSchemeDto.Assignment assignment(Concert concert) {
        HallScheme scheme = libraryScheme(concert);
        boolean updateAvailable = scheme != null
                && scheme.getStatus() == HallSchemeStatus.PUBLISHED
                && concert.getSchemeVersion() != null
                && scheme.getVersion() > concert.getSchemeVersion();
        return new ConcertSchemeDto.Assignment(
                concert.getId(),
                concert.getSalesSchemeUrl(),
                concert.getSchemeId(),
                scheme == null ? null : scheme.getName(),
                concert.getSchemeVersion(),
                scheme == null ? null : scheme.getVersion(),
                scheme == null ? null : scheme.getStatus().name(),
                updateAvailable
        );
    }

    private HallScheme libraryScheme(Concert concert) {
        if (concert.getSchemeId() == null) {
            return null;
        }
        return hallSchemeRepository.findById(concert.getSchemeId()).orElse(null);
    }

    private List<Seat> schemeSeats(Long concertId, Long sessionId) {
        var session = concertSessionService.lookup(concertId, sessionId, false);
        if (session == null) {
            return seatRepository.findAllByConcertId(concertId);
        }
        return seatRepository.findAllBySessionId(session.getId());
    }

    private Concert findConcert(Long id) {
        return concertRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено"));
    }

    private Path uploadRoot() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private String readConcertSvg(Concert concert) {
        String url = concert.getSalesSchemeUrl();
        if (url == null || url.isBlank()) {
            return null;
        }
        String prefix = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        if (!url.startsWith(prefix)) {
            return null;
        }
        Path root = uploadRoot();
        Path file = root.resolve(url.substring(prefix.length())).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return null;
        }
    }

    private static boolean zoneCategoryChanged(Seat seat, SeatCategory category) {
        return seat.getCategory() == null || !Objects.equals(seat.getCategory().getId(), category.getId());
    }

    private static String zoneColor(int index) {
        String[] colors = {"#0d6efd", "#198754", "#6f42c1", "#d63384", "#fd7e14", "#20c997", "#dc3545", "#0dcaf0"};
        return colors[Math.floorMod(index, colors.length)];
    }

    /** Список мест схемы по зонам, рядам и местам для назначения цены каждому месту. */
    @Transactional(readOnly = true)
    public ConcertSchemeDto.PricingLayout pricingLayout(Long concertId) {
        return pricingLayout(concertId, null);
    }

    @Transactional(readOnly = true)
    public ConcertSchemeDto.PricingLayout pricingLayout(Long concertId, Long sessionId) {
        concertAccess.assertCanManage(concertId);
        Concert concert = findConcert(concertId);
        String svg = readConcertSvg(concert);
        if (svg == null) {
            return new ConcertSchemeDto.PricingLayout(false, false, null, 0, List.of());
        }
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(svg, List.of());
        Map<String, com.surnekev.ticketing.service.scheme.SchemeSeatZones.Location> locations =
                com.surnekev.ticketing.service.scheme.SchemeSeatZones.read(svg);
        Map<String, Seat> existing = new LinkedHashMap<>();
        schemeSeats(concertId, sessionId)
                .forEach(seat -> existing.putIfAbsent(seat.getTableNumber() + "-" + seat.getChairNumber(), seat));

        List<ConcertSchemeDto.PricingSeat> result = new ArrayList<>();
        for (SchemeMarkupAnalyzer.TableLayout table : report.tables()) {
            if (table.tableNumber() < 1) {
                continue;
            }
            for (Integer chair : table.chairs()) {
                com.surnekev.ticketing.service.scheme.SchemeSeatZones.Location location =
                        locations.get(table.tableNumber() + "-" + chair);
                String zone = location == null ? null : location.zoneName();
                int displayRow = location == null || location.displayRow() == null ? table.tableNumber() : location.displayRow();
                result.add(pricingSeat(table.tableNumber(), chair, zone, displayRow,
                        existing.get(table.tableNumber() + "-" + chair)));
            }
        }
        boolean zoned = com.surnekev.ticketing.service.scheme.SchemeSeatZones.hasZones(svg);
        if (zoned) {
            result.replaceAll(seat -> seat.zoneName() == null || seat.zoneName().isBlank()
                    ? new ConcertSchemeDto.PricingSeat(seat.tableNumber(), seat.chairNumber(), "Места", seat.displayRowNumber(),
                    seat.seatId(), seat.categoryId(), seat.categoryName(), seat.priceCents(), seat.priceOverrideCents(), seat.status())
                    : seat);
        }
        result.sort(java.util.Comparator
                .comparing((ConcertSchemeDto.PricingSeat seat) -> seat.zoneName() == null ? "" : seat.zoneName())
                .thenComparingInt(ConcertSchemeDto.PricingSeat::displayRowNumber)
                .thenComparingInt(ConcertSchemeDto.PricingSeat::chairNumber));

        List<Seat> danceFloor = existing.values().stream().filter(seat -> seat.getTableNumber() == 0).toList();
        int danceFloorPrice = danceFloor.stream()
                .mapToInt(seat -> seat.getPriceOverrideCents() != null ? seat.getPriceOverrideCents()
                        : seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents())
                .findFirst().orElse(0);
        Integer capacity = report.hasDanceFloor()
                ? (danceFloor.isEmpty() ? report.danceFloorCapacity() : danceFloor.size())
                : null;
        return new ConcertSchemeDto.PricingLayout(zoned, report.hasDanceFloor(), capacity, danceFloorPrice, result);
    }

    private static ConcertSchemeDto.PricingSeat pricingSeat(int table, int chair, String zone, int displayRow, Seat seat) {
        if (seat == null) {
            return new ConcertSchemeDto.PricingSeat(table, chair, zone, displayRow, null, null, null, 0, null, null);
        }
        int price = seat.getPriceOverrideCents() != null
                ? seat.getPriceOverrideCents()
                : seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
        return new ConcertSchemeDto.PricingSeat(
                table,
                chair,
                zone,
                displayRow,
                seat.getId(),
                seat.getCategory() == null ? null : seat.getCategory().getId(),
                seat.getCategory() == null ? null : seat.getCategory().getName(),
                price,
                seat.getPriceOverrideCents(),
                seat.getStatus() == null ? null : seat.getStatus().name()
        );
    }

    private Map<Integer, TreeSet<Integer>> schemePositions(SchemeMarkupAnalyzer.Report report, Integer requestedDanceFloorCapacity) {
        Map<Integer, TreeSet<Integer>> positions = new TreeMap<>();
        for (SchemeMarkupAnalyzer.TableLayout table : report.tables()) {
            if (table.tableNumber() < 1 || table.chairs().isEmpty()) {
                continue;
            }
            positions.computeIfAbsent(table.tableNumber(), ignored -> new TreeSet<>()).addAll(table.chairs());
        }
        if (report.hasDanceFloor()) {
            int capacity = requestedDanceFloorCapacity != null && requestedDanceFloorCapacity > 0
                    ? requestedDanceFloorCapacity
                    : report.danceFloorCapacity() == null ? 0 : report.danceFloorCapacity();
            if (capacity <= 0) {
                throw new IllegalArgumentException("Укажите вместимость танцпола");
            }
            if (capacity > 10000) {
                throw new IllegalArgumentException("Вместимость танцпола слишком большая");
            }
            TreeSet<Integer> chairs = new TreeSet<>();
            for (int i = 1; i <= capacity; i++) {
                chairs.add(i);
            }
            positions.put(0, chairs);
        }
        return positions;
    }

    private Map<Integer, TreeSet<Integer>> databasePositions(List<Seat> seats) {
        Map<Integer, TreeSet<Integer>> positions = new TreeMap<>();
        for (Seat seat : seats) {
            positions.computeIfAbsent(seat.getTableNumber(), ignored -> new TreeSet<>()).add(seat.getChairNumber());
        }
        return positions;
    }

    private List<ConcertSchemeDto.TableDifference> differences(SchemeMarkupAnalyzer.Report report, List<Seat> seats) {
        if (seats.isEmpty()) {
            return List.of();
        }
        Map<Integer, TreeSet<Integer>> scheme = new TreeMap<>();
        for (SchemeMarkupAnalyzer.TableLayout table : report.tables()) {
            scheme.put(table.tableNumber(), new TreeSet<>(table.chairs()));
        }
        if (report.hasDanceFloor()) {
            TreeSet<Integer> dance = new TreeSet<>();
            int capacity = report.danceFloorCapacity() == null ? 0 : report.danceFloorCapacity();
            for (int i = 1; i <= capacity; i++) {
                dance.add(i);
            }
            scheme.put(0, dance);
        }
        Map<Integer, TreeSet<Integer>> database = databasePositions(seats);
        TreeSet<Integer> tables = new TreeSet<>();
        tables.addAll(scheme.keySet());
        tables.addAll(database.keySet());
        List<ConcertSchemeDto.TableDifference> result = new ArrayList<>();
        for (Integer table : tables) {
            TreeSet<Integer> onScheme = scheme.getOrDefault(table, new TreeSet<>());
            TreeSet<Integer> inDatabase = database.getOrDefault(table, new TreeSet<>());
            if (onScheme.equals(inDatabase)) {
                continue;
            }
            String label = table == 0 ? "Танцпол" : "Стол " + table;
            String message;
            if (onScheme.isEmpty()) {
                message = label + ": есть в базе, на схеме отсутствует";
            } else if (inDatabase.isEmpty()) {
                message = label + ": есть на схеме, в базе отсутствует";
            } else {
                message = label + ": на схеме мест " + onScheme.size() + ", в базе " + inDatabase.size();
            }
            result.add(new ConcertSchemeDto.TableDifference(table, new ArrayList<>(onScheme), new ArrayList<>(inDatabase), message));
        }
        return result;
    }

    private ConcertSchemeDto.Check compare(Concert concert, List<Seat> seats) {
        String svg = readConcertSvg(concert);
        if (svg == null) {
            List<ConcertSchemeDto.SeatPosition> databaseOnly = seats.stream()
                    .map(seat -> new ConcertSchemeDto.SeatPosition(seat.getTableNumber(), seat.getChairNumber()))
                    .toList();
            return new ConcertSchemeDto.Check(concert.getId(), false, 0, 0, databaseOnly.size(),
                    List.of(), List.of(), databaseOnly, null, countDanceFloor(seats), false);
        }
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(svg, List.of());
        Map<String, ConcertSchemeDto.SeatPosition> scheme = new LinkedHashMap<>();
        for (SchemeMarkupAnalyzer.TableLayout table : report.tables()) {
            for (Integer chair : table.chairs()) {
                scheme.put(table.tableNumber() + "-" + chair, new ConcertSchemeDto.SeatPosition(table.tableNumber(), chair));
            }
        }
        Map<String, ConcertSchemeDto.SeatPosition> database = new LinkedHashMap<>();
        for (Seat seat : seats) {
            if (seat.getTableNumber() == 0) {
                continue;
            }
            database.put(seat.getTableNumber() + "-" + seat.getChairNumber(),
                    new ConcertSchemeDto.SeatPosition(seat.getTableNumber(), seat.getChairNumber()));
        }
        List<ConcertSchemeDto.SeatPosition> matched = new ArrayList<>();
        List<ConcertSchemeDto.SeatPosition> missingInDatabase = new ArrayList<>();
        List<ConcertSchemeDto.SeatPosition> missingOnScheme = new ArrayList<>();
        scheme.forEach((key, position) -> {
            if (database.containsKey(key)) {
                matched.add(position);
            } else {
                missingInDatabase.add(position);
            }
        });
        database.forEach((key, position) -> {
            if (!scheme.containsKey(key)) {
                missingOnScheme.add(position);
            }
        });

        int databaseDanceFloor = countDanceFloor(seats);
        Integer schemeDanceFloor = report.hasDanceFloor() ? report.danceFloorCapacity() : null;
        boolean danceMatches;
        if (!report.hasDanceFloor()) {
            danceMatches = databaseDanceFloor == 0;
        } else if (schemeDanceFloor == null || schemeDanceFloor <= 0) {
            danceMatches = databaseDanceFloor > 0;
        } else {
            danceMatches = databaseDanceFloor == schemeDanceFloor;
        }

        return new ConcertSchemeDto.Check(
                concert.getId(),
                true,
                matched.size(),
                missingInDatabase.size(),
                missingOnScheme.size(),
                matched,
                missingInDatabase,
                missingOnScheme,
                report.hasDanceFloor() ? (schemeDanceFloor == null ? 0 : schemeDanceFloor) : null,
                databaseDanceFloor,
                danceMatches
        );
    }

    private int countDanceFloor(List<Seat> seats) {
        return (int) seats.stream().filter(seat -> seat.getTableNumber() == 0).count();
    }

    private boolean hasSold(List<Seat> seats) {
        if (seats.stream().anyMatch(seat -> seat.getStatus() == SeatStatus.SOLD)) {
            return true;
        }
        if (seats.isEmpty()) {
            return false;
        }
        return ticketRepository.countActiveBySeatIds(seats.stream().map(Seat::getId).toList()) > 0;
    }
}
