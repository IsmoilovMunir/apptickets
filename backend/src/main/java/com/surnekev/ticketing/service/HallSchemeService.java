package com.surnekev.ticketing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import com.surnekev.ticketing.dto.HallSchemeDto;
import com.surnekev.ticketing.dto.HallSchemeRequest;
import com.surnekev.ticketing.repository.HallSchemeRepository;
import com.surnekev.ticketing.dto.HallSchemeSourceDto;
import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;
import com.surnekev.ticketing.service.scheme.SchemeSourceRenderer;
import com.surnekev.ticketing.service.scheme.SvgSanitizer;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HallSchemeService {

    private final HallSchemeRepository repository;
    private final ConcertAccess concertAccess;
    private final SvgSanitizer sanitizer;
    private final SchemeMarkupAnalyzer analyzer;
    private final SchemeSourceRenderer renderer;
    private final ObjectMapper objectMapper;
    private final VenueService venueService;

    @Transactional(readOnly = true)
    public List<HallSchemeDto> list(String status, String query) {
        AdminUser user = requireReader();
        boolean staff = isStaff(user);
        List<HallScheme> schemes;
        if (!staff) {
            schemes = repository.findByStatusOrderByUpdatedAtDesc(HallSchemeStatus.PUBLISHED);
        } else if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            schemes = repository.findByStatusOrderByUpdatedAtDesc(parseStatus(status));
        } else {
            schemes = repository.findAllByOrderByUpdatedAtDesc();
        }

        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return schemes.stream()
                .filter(scheme -> needle.isEmpty() || matches(scheme, needle))
                .map(scheme -> toDto(scheme, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public HallSchemeDto get(Long id) {
        return toDto(requireVisible(id), true);
    }

    @Transactional(readOnly = true)
    public String svg(Long id) {
        HallScheme scheme = requireVisible(id);
        if (scheme.getSvgContent() == null || scheme.getSvgContent().isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "У схемы ещё нет SVG");
        }
        return scheme.getSvgContent();
    }

    @Transactional
    public HallSchemeDto create(HallSchemeRequest request) {
        AdminUser user = requireStaff();
        Instant now = Instant.now();
        HallScheme scheme = HallScheme.builder()
                .name(request.name().trim())
                .venue(trimToNull(request.venue()))
                .city(trimToNull(request.city()))
                .description(trimToNull(request.description()))
                .status(HallSchemeStatus.DRAFT)
                .version(1)
                .sourceType("EDITOR")
                .sourceJson(renderer.initialEditorSource())
                .createdBy(user.getUsername())
                .createdAt(now)
                .updatedAt(now)
                .layoutJson(writeReport(analyzer.analyze("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>", List.of())))
                .build();
        if (request.venueId() != null && request.venueId() > 0) {
            venueService.bindScheme(scheme, request.venueId());
        }
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto importSvg(MultipartFile file, String name, String venue, String city, String description, Long venueId) {
        AdminUser user = requireStaff();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Выберите файл SVG");
        }
        if (file.getSize() > SvgSanitizer.MAX_BYTES) {
            throw new IllegalArgumentException("Файл SVG больше 10 МБ");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!originalName.toLowerCase(Locale.ROOT).endsWith(".svg")) {
            throw new IllegalArgumentException("Можно импортировать только файл SVG");
        }

        String source;
        try {
            source = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось прочитать файл SVG");
        }

        SvgSanitizer.Result sanitized = sanitizer.sanitize(source);
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(sanitized.svg(), sanitized.warnings());

        String schemeName = name == null || name.isBlank()
                ? originalName.substring(0, originalName.length() - 4)
                : name.trim();
        if (schemeName.isBlank()) {
            schemeName = "Импортированная схема";
        }
        if (schemeName.length() > 255) {
            schemeName = schemeName.substring(0, 255);
        }

        Instant now = Instant.now();
        HallScheme scheme = HallScheme.builder()
                .name(schemeName)
                .venue(limit(trimToNull(venue), 255, "Название площадки"))
                .city(limit(trimToNull(city), 255, "Название города"))
                .description(limit(trimToNull(description), 5000, "Описание"))
                .status(HallSchemeStatus.DRAFT)
                .svgContent(sanitized.svg())
                .sourceJson(renderer.initialImportSource(sanitized.svg()))
                .layoutJson(writeReport(report))
                .version(1)
                .sourceType("IMPORT")
                .createdBy(user.getUsername())
                .createdAt(now)
                .updatedAt(now)
                .build();
        if (venueId != null && venueId > 0) {
            venueService.bindScheme(scheme, venueId);
        }
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto update(Long id, HallSchemeRequest request) {
        requireStaff();
        HallScheme scheme = find(id);
        scheme.setName(request.name().trim());
        if (request.venueId() != null && request.venueId() > 0) {
            venueService.bindScheme(scheme, request.venueId());
        } else {
            if (request.venueId() != null) {
                scheme.setVenueId(null);
            }
            scheme.setVenue(trimToNull(request.venue()));
            scheme.setCity(trimToNull(request.city()));
        }
        scheme.setDescription(trimToNull(request.description()));
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto replaceSvg(Long id, MultipartFile file) {
        requireStaff();
        HallScheme scheme = find(id);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Выберите файл SVG");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!originalName.toLowerCase(Locale.ROOT).endsWith(".svg")) {
            throw new IllegalArgumentException("Можно загрузить только файл SVG");
        }
        if (file.getSize() > SvgSanitizer.MAX_BYTES) {
            throw new IllegalArgumentException("Файл SVG больше 10 МБ");
        }
        String source;
        try {
            source = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось прочитать файл SVG");
        }
        SvgSanitizer.Result sanitized = sanitizer.sanitize(source);
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(sanitized.svg(), sanitized.warnings());
        if (scheme.getStatus() == HallSchemeStatus.PUBLISHED && !report.publishable()) {
            throw new IllegalArgumentException("Опубликованную схему нельзя заменить файлом с ошибками разметки: "
                    + report.errors().stream().map(SchemeMarkupAnalyzer.Issue::message).collect(Collectors.joining("; ")));
        }
        boolean changed = !sanitized.svg().equals(scheme.getSvgContent());
        scheme.setSvgContent(sanitized.svg());
        scheme.setLayoutJson(writeReport(report));
        scheme.setSourceType("IMPORT");
        scheme.setSourceJson(renderer.initialImportSource(sanitized.svg()));
        if (changed) {
            scheme.setVersion(scheme.getVersion() + 1);
        }
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    @Transactional(readOnly = true)
    public HallSchemeSourceDto getSource(Long id) {
        requireStaff();
        HallScheme scheme = find(id);
        String sourceJson = currentSource(scheme);
        JsonNode source = renderer.parse(sourceJson);
        return new HallSchemeSourceDto(
                scheme.getId(),
                scheme.getName(),
                scheme.getStatus().name(),
                source.path("mode").asText("editor"),
                scheme.getVersion(),
                source,
                scheme.getSvgContent(),
                readReport(scheme)
        );
    }

    @Transactional
    public HallSchemeSourceDto saveSource(Long id, JsonNode source) {
        requireStaff();
        if (source == null || !source.isObject()) {
            throw new IllegalArgumentException("Исходник схемы должен быть объектом JSON");
        }
        HallScheme scheme = find(id);
        SchemeSourceRenderer.Rendered rendered = renderer.render(source.toString());
        SchemeMarkupAnalyzer.Report report = mergeReport(
                analyzer.analyze(rendered.svg(), List.of()),
                rendered.extraIssues(),
                "editor".equals(rendered.mode())
        );

        if (scheme.getStatus() == HallSchemeStatus.PUBLISHED && !report.publishable()) {
            throw new IllegalArgumentException("Опубликованную схему нельзя сохранить с ошибками разметки: "
                    + report.errors().stream().map(SchemeMarkupAnalyzer.Issue::message).collect(Collectors.joining("; "))
                    + ". Снимите схему с публикации или исправьте ошибки");
        }

        boolean changed = !rendered.svg().equals(scheme.getSvgContent());
        scheme.setSourceJson(rendered.sourceJson());
        scheme.setSvgContent(rendered.svg());
        scheme.setLayoutJson(writeReport(report));
        scheme.setSourceType("editor".equals(rendered.mode()) ? "EDITOR" : "IMPORT");
        if (changed) {
            scheme.setVersion(scheme.getVersion() + 1);
        }
        scheme.setUpdatedAt(Instant.now());
        repository.save(scheme);
        return getSource(id);
    }

    private String currentSource(HallScheme scheme) {
        if (scheme.getSourceJson() != null && !scheme.getSourceJson().isBlank()) {
            return scheme.getSourceJson();
        }
        if (scheme.getSvgContent() != null && !scheme.getSvgContent().isBlank()) {
            return renderer.initialImportSource(scheme.getSvgContent());
        }
        return renderer.initialEditorSource();
    }

    private SchemeMarkupAnalyzer.Report mergeReport(SchemeMarkupAnalyzer.Report base,
                                                    List<SchemeMarkupAnalyzer.Issue> extra,
                                                    boolean editor) {
        List<SchemeMarkupAnalyzer.Issue> errors = new ArrayList<>(base.errors());
        List<SchemeMarkupAnalyzer.Issue> warnings = new ArrayList<>();
        for (SchemeMarkupAnalyzer.Issue warning : base.warnings()) {
            if (editor && "MULTIPLE_DANCE_FLOORS".equals(warning.code())) {
                continue;
            }
            if (editor && "DANCE_FLOOR_CAPACITY".equals(warning.code())) {
                continue;
            }
            warnings.add(warning);
        }
        for (SchemeMarkupAnalyzer.Issue issue : extra) {
            if ("error".equals(issue.level())) {
                errors.add(issue);
            } else {
                warnings.add(issue);
            }
        }
        return new SchemeMarkupAnalyzer.Report(
                base.tablesCount(),
                base.seatsCount(),
                base.hasDanceFloor(),
                base.danceFloorElements(),
                base.danceFloorCapacity(),
                base.unmarkedCircles(),
                base.tables(),
                errors,
                warnings,
                errors.isEmpty()
        );
    }

    @Transactional
    public HallSchemeDto duplicate(Long id) {
        AdminUser user = requireStaff();
        HallScheme source = find(id);
        Instant now = Instant.now();
        String name = source.getName() + " (копия)";
        if (name.length() > 255) {
            name = name.substring(0, 255);
        }
        HallScheme copy = HallScheme.builder()
                .name(name)
                .venue(source.getVenue())
                .city(source.getCity())
                .venueId(source.getVenueId())
                .description(source.getDescription())
                .status(HallSchemeStatus.DRAFT)
                .sourceJson(source.getSourceJson())
                .svgContent(source.getSvgContent())
                .layoutJson(source.getLayoutJson())
                .version(1)
                .sourceType(source.getSourceType())
                .createdBy(user.getUsername())
                .createdAt(now)
                .updatedAt(now)
                .build();
        return toDto(repository.save(copy), true);
    }

    @Transactional
    public HallSchemeDto publish(Long id) {
        requireStaff();
        HallScheme scheme = find(id);
        SchemeMarkupAnalyzer.Report report = readReport(scheme);
        if (scheme.getSvgContent() == null || scheme.getSvgContent().isBlank()) {
            throw new IllegalArgumentException("У схемы нет SVG, публикация невозможна");
        }
        if (report == null || !report.publishable()) {
            String details = report == null ? "" : report.errors().stream()
                    .map(SchemeMarkupAnalyzer.Issue::message)
                    .collect(Collectors.joining("; "));
            throw new IllegalArgumentException("Схему нельзя опубликовать, пока в разметке есть ошибки"
                    + (details.isBlank() ? "" : ": " + details));
        }
        scheme.setStatus(HallSchemeStatus.PUBLISHED);
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto unpublish(Long id) {
        requireStaff();
        HallScheme scheme = find(id);
        scheme.setStatus(HallSchemeStatus.DRAFT);
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto archive(Long id) {
        requireStaff();
        HallScheme scheme = find(id);
        scheme.setStatus(HallSchemeStatus.ARCHIVED);
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    @Transactional
    public HallSchemeDto restore(Long id) {
        requireStaff();
        HallScheme scheme = find(id);
        scheme.setStatus(HallSchemeStatus.DRAFT);
        scheme.setUpdatedAt(Instant.now());
        return toDto(repository.save(scheme), true);
    }

    private HallSchemeDto toDto(HallScheme scheme, boolean includeLayout) {
        SchemeMarkupAnalyzer.Report report = readReport(scheme);
        return new HallSchemeDto(
                scheme.getId(),
                scheme.getName(),
                scheme.getVenue(),
                scheme.getCity(),
                scheme.getDescription(),
                scheme.getStatus().name(),
                scheme.getSourceType(),
                scheme.getVersion(),
                scheme.getCreatedBy(),
                scheme.getCreatedAt(),
                scheme.getUpdatedAt(),
                scheme.getSvgContent() != null && !scheme.getSvgContent().isBlank(),
                report == null ? 0 : report.tablesCount(),
                report == null ? 0 : report.seatsCount(),
                report != null && report.hasDanceFloor(),
                report == null ? null : report.danceFloorCapacity(),
                report == null ? 0 : report.errors().size(),
                report == null ? 0 : report.warnings().size(),
                report != null && report.publishable() && scheme.getSvgContent() != null,
                includeLayout ? report : null,
                scheme.getVenueId()
        );
    }

    private SchemeMarkupAnalyzer.Report readReport(HallScheme scheme) {
        if (scheme.getLayoutJson() == null || scheme.getLayoutJson().isBlank()) {
            if (scheme.getSvgContent() == null || scheme.getSvgContent().isBlank()) {
                return analyzer.analyze("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>", List.of());
            }
            return analyzer.analyze(scheme.getSvgContent(), List.of());
        }
        try {
            return objectMapper.readValue(scheme.getLayoutJson(), SchemeMarkupAnalyzer.Report.class);
        } catch (JsonProcessingException ex) {
            if (scheme.getSvgContent() != null) {
                return analyzer.analyze(scheme.getSvgContent(), List.of());
            }
            return null;
        }
    }

    private String writeReport(SchemeMarkupAnalyzer.Report report) {
        try {
            return objectMapper.writeValueAsString(report);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Не удалось сохранить результат проверки схемы", ex);
        }
    }

    private HallScheme find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Схема не найдена"));
    }

    private HallScheme requireVisible(Long id) {
        AdminUser user = requireReader();
        HallScheme scheme = find(id);
        if (!isStaff(user) && scheme.getStatus() != HallSchemeStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Схема не найдена");
        }
        return scheme;
    }

    private AdminUser requireReader() {
        AdminUser user = concertAccess.currentUser();
        Set<AdminRole> roles = user.getRoles() == null ? Set.of() : user.getRoles();
        if (!isStaff(user) && !roles.contains(AdminRole.ORGANIZER)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к библиотеке схем");
        }
        return user;
    }

    private AdminUser requireStaff() {
        AdminUser user = concertAccess.currentUser();
        if (!isStaff(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Библиотеку схем изменяет администратор платформы");
        }
        return user;
    }

    private boolean isStaff(AdminUser user) {
        return concertAccess.isPlatformStaff(user);
    }

    private HallSchemeStatus parseStatus(String status) {
        try {
            return HallSchemeStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный статус схемы: " + status);
        }
    }

    private boolean matches(HallScheme scheme, String needle) {
        return contains(scheme.getName(), needle)
                || contains(scheme.getVenue(), needle)
                || contains(scheme.getCity(), needle);
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String limit(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(label + ": не длиннее " + max + " символов");
        }
        return value;
    }
}
