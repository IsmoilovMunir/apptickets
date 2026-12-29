package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.HallSchemeDto;
import com.surnekev.ticketing.dto.HallSchemeRequest;
import com.surnekev.ticketing.dto.HallSchemeSourceDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.surnekev.ticketing.service.HallSchemeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/admin/schemes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class HallSchemeController {

    private final HallSchemeService hallSchemeService;

    @GetMapping
    public List<HallSchemeDto> list(@RequestParam(value = "status", required = false) String status,
                                    @RequestParam(value = "query", required = false) String query) {
        return hallSchemeService.list(status, query);
    }

    @GetMapping("/{id}")
    public HallSchemeDto get(@PathVariable Long id) {
        return hallSchemeService.get(id);
    }

    @GetMapping(value = "/{id}/svg", produces = "image/svg+xml")
    public ResponseEntity<String> svg(@PathVariable Long id,
                                      @RequestParam(value = "download", defaultValue = "false") boolean download) {
        HallSchemeDto scheme = hallSchemeService.get(id);
        String svg = hallSchemeService.svg(id);
        String filename = URLEncoder.encode(scheme.name() + ".svg", StandardCharsets.UTF_8).replace("+", "%20");
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/svg+xml;charset=UTF-8"))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:; sandbox");
        if (download) {
            response.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename);
        } else {
            response.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + filename);
        }
        return response.body(svg);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto create(@RequestBody @Valid HallSchemeRequest request) {
        return hallSchemeService.create(request);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto importSvg(@RequestParam("file") MultipartFile file,
                                   @RequestParam(value = "name", required = false) String name,
                                   @RequestParam(value = "venue", required = false) String venue,
                                   @RequestParam(value = "city", required = false) String city,
                                   @RequestParam(value = "description", required = false) String description,
                                   @RequestParam(value = "venueId", required = false) Long venueId) {
        return hallSchemeService.importSvg(file, name, venue, city, description, venueId);
    }

    @GetMapping("/{id}/source")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeSourceDto source(@PathVariable Long id) {
        return hallSchemeService.getSource(id);
    }

    @PutMapping("/{id}/source")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeSourceDto saveSource(@PathVariable Long id, @RequestBody JsonNode source) {
        return hallSchemeService.saveSource(id, source);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto update(@PathVariable Long id, @RequestBody @Valid HallSchemeRequest request) {
        return hallSchemeService.update(id, request);
    }

    @PostMapping(value = "/{id}/svg", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto replaceSvg(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return hallSchemeService.replaceSvg(id, file);
    }

    @PostMapping("/{id}/duplicate")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto duplicate(@PathVariable Long id) {
        return hallSchemeService.duplicate(id);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto publish(@PathVariable Long id) {
        return hallSchemeService.publish(id);
    }

    @PostMapping("/{id}/unpublish")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto unpublish(@PathVariable Long id) {
        return hallSchemeService.unpublish(id);
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto archive(@PathVariable Long id) {
        return hallSchemeService.archive(id);
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto restore(@PathVariable Long id) {
        return hallSchemeService.restore(id);
    }
}
