package com.surnekev.ticketing.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.HallSchemeRepository;
import com.surnekev.ticketing.service.scheme.SchemeMarkupAnalyzer;
import com.surnekev.ticketing.service.scheme.SchemeSourceRenderer;
import com.surnekev.ticketing.service.scheme.SvgSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Начальное наполнение библиотеки прежними схемами:
 * встроенными hall.svg и hall2.svg и файлами, загруженными к мероприятиям.
 * Схемы добавляются черновиками. Схемы мероприятий не изменяются.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LegacySchemeLibrarySeeder implements ApplicationRunner {

    static final String SEED_KEY = "legacy-schemes";

    private final HallSchemeRepository hallSchemeRepository;
    private final ConcertRepository concertRepository;
    private final SvgSanitizer sanitizer;
    private final SchemeMarkupAnalyzer analyzer;
    private final SchemeSourceRenderer renderer;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Value("${file.upload.directory:uploads}")
    private String uploadDir;

    @Value("${scheme-library.seed-legacy:true}")
    private boolean enabled;

    private record Candidate(String name, String source, String description, String svg) {
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            transactionTemplate.executeWithoutResult(status -> seed());
        } catch (Exception ex) {
            log.error("Не удалось перенести прежние схемы в библиотеку: {}", ex.getMessage(), ex);
        }
    }

    private void seed() {
        Integer done = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM scheme_library_seed WHERE seed_key = ?", Integer.class, SEED_KEY);
        if (done != null && done > 0) {
            return;
        }

        Set<String> known = new HashSet<>();
        for (HallScheme scheme : hallSchemeRepository.findAll()) {
            if (scheme.getSvgContent() != null) {
                known.add(scheme.getSvgContent());
            }
        }

        List<Concert> concerts = concertRepository.findAll();
        int imported = 0;
        for (Candidate candidate : candidates(concerts)) {
            if (candidate.svg().getBytes(StandardCharsets.UTF_8).length > SvgSanitizer.MAX_BYTES) {
                log.warn("Прежняя схема «{}» больше 10 МБ и не перенесена в библиотеку", candidate.name());
                continue;
            }
            SvgSanitizer.Result sanitized;
            try {
                sanitized = sanitizer.sanitize(candidate.svg());
            } catch (RuntimeException ex) {
                log.warn("Прежняя схема «{}» не перенесена в библиотеку: {}", candidate.name(), ex.getMessage());
                continue;
            }
            if (!known.add(sanitized.svg())) {
                continue;
            }
            SchemeMarkupAnalyzer.Report report = analyzer.analyze(sanitized.svg(), sanitized.warnings());
            Instant now = Instant.now();
            hallSchemeRepository.save(HallScheme.builder()
                    .name(candidate.name())
                    .description(candidate.description())
                    .status(HallSchemeStatus.DRAFT)
                    .svgContent(sanitized.svg())
                    .sourceJson(renderer.initialImportSource(sanitized.svg()))
                    .layoutJson(writeReport(report))
                    .version(1)
                    .sourceType("IMPORT")
                    .createdBy("перенос прежних схем")
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
            imported++;
            log.info("Прежняя схема «{}» добавлена в библиотеку черновиком из {}", candidate.name(), candidate.source());
        }

        jdbcTemplate.update(
                "INSERT INTO scheme_library_seed (seed_key, imported) VALUES (?, ?) ON CONFLICT (seed_key) DO NOTHING",
                SEED_KEY, imported);
        log.info("Перенос прежних схем в библиотеку завершён, добавлено: {}", imported);
    }

    private List<Candidate> candidates(List<Concert> concerts) {
        List<Candidate> result = new ArrayList<>();
        addClasspath(result, "scheme-library/hall.svg", "hall.svg",
                "Встроенная схема зала hall.svg, которую страница покупки показывает у мероприятий без своей схемы.");
        addClasspath(result, "scheme-library/hall2.svg", "hall2.svg",
                "Прежняя схема зала hall2.svg.");

        Path directory = Path.of(uploadDir).toAbsolutePath().normalize().resolve("schemes");
        if (!Files.isDirectory(directory)) {
            return result;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(directory)) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".svg"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException ex) {
            log.warn("Не удалось прочитать каталог загруженных схем {}: {}", directory, ex.getMessage());
            return result;
        }
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            String url = "/uploads/schemes/" + fileName;
            List<String> usedBy = concerts.stream()
                    .filter(concert -> url.equals(concert.getSalesSchemeUrl()))
                    .map(concert -> "«" + concert.getTitle() + "»")
                    .toList();
            String name = usedBy.isEmpty()
                    ? "Загруженная схема " + fileName.substring(0, Math.min(8, fileName.length()))
                    : "Схема мероприятия " + String.join(", ", usedBy);
            if (name.length() > 255) {
                name = name.substring(0, 255);
            }
            String description = "Перенесено из загруженного файла " + url + "."
                    + (usedBy.isEmpty()
                    ? " Файл сейчас не привязан к мероприятию."
                    : " Файл используется мероприятием " + String.join(", ", usedBy) + ".");
            try {
                result.add(new Candidate(name, url, description, Files.readString(file, StandardCharsets.UTF_8)));
            } catch (IOException ex) {
                log.warn("Не удалось прочитать загруженную схему {}: {}", file, ex.getMessage());
            }
        }
        return result;
    }

    private void addClasspath(List<Candidate> result, String resource, String name, String description) {
        ClassPathResource file = new ClassPathResource(resource);
        if (!file.exists()) {
            return;
        }
        try (InputStream input = file.getInputStream()) {
            result.add(new Candidate(name, resource, description,
                    new String(input.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (IOException ex) {
            log.warn("Не удалось прочитать прежнюю схему {}: {}", resource, ex.getMessage());
        }
    }

    private String writeReport(SchemeMarkupAnalyzer.Report report) {
        try {
            return objectMapper.writeValueAsString(report);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Не удалось сохранить результат проверки схемы", ex);
        }
    }
}
