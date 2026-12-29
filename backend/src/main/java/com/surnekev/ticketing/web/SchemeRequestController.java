package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.HallSchemeDto;
import com.surnekev.ticketing.dto.SchemeRequestDto;
import com.surnekev.ticketing.service.SchemeRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/scheme-requests")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class SchemeRequestController {

    private final SchemeRequestService schemeRequestService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SchemeRequestDto create(@RequestParam("title") String title,
                                   @RequestParam(value = "comment", required = false) String comment,
                                   @RequestParam(value = "contactEmail", required = false) String contactEmail,
                                   @RequestParam(value = "concertId", required = false) Long concertId,
                                   @RequestParam(value = "files", required = false) List<MultipartFile> files) {
        return schemeRequestService.create(title, comment, contactEmail, concertId, files);
    }

    @GetMapping
    public List<SchemeRequestDto> list(@RequestParam(value = "status", required = false) String status) {
        return schemeRequestService.list(status);
    }

    @GetMapping("/new-count")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Map<String, Long> newCount() {
        return Map.of("count", schemeRequestService.countNew());
    }

    @GetMapping("/contact-email")
    public Map<String, String> contactEmail() {
        return Map.of("email", schemeRequestService.defaultContactEmail());
    }

    @GetMapping("/{id}")
    public SchemeRequestDto get(@PathVariable Long id) {
        return schemeRequestService.get(id);
    }

    @GetMapping("/{id}/files/{fileId}")
    public ResponseEntity<Resource> file(@PathVariable Long id,
                                         @PathVariable Long fileId,
                                         @RequestParam(value = "download", defaultValue = "false") boolean download) {
        SchemeRequestService.StoredFile stored = schemeRequestService.file(id, fileId);
        String contentType = stored.file().getContentType();
        boolean inline = !download && !"image/svg+xml".equals(contentType);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(stored.file().getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; img-src data:; style-src 'unsafe-inline'; sandbox")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(stored.resource());
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public SchemeRequestDto updateStatus(@PathVariable Long id, @RequestBody SchemeRequestDto.StatusRequest body) {
        return schemeRequestService.updateStatus(id, body);
    }

    @PutMapping("/{id}/scheme")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public SchemeRequestDto linkScheme(@PathVariable Long id, @RequestBody SchemeRequestDto.SchemeLinkRequest body) {
        return schemeRequestService.linkScheme(id, body == null ? null : body.schemeId());
    }

    @PostMapping("/{id}/create-scheme")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HallSchemeDto createScheme(@PathVariable Long id,
                                      @RequestParam(value = "fileId", required = false) Long fileId) {
        return schemeRequestService.createScheme(id, fileId);
    }
}
