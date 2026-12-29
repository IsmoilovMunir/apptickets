package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.MailingDto;
import com.surnekev.ticketing.dto.MailingPreviewDto;
import com.surnekev.ticketing.dto.SendMailingRequest;
import com.surnekev.ticketing.service.MailingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/mailings")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class MailingController {

    private final MailingService mailingService;

    @GetMapping
    public List<MailingDto> list(@RequestParam(required = false) Long concertId) {
        return mailingService.list(concertId);
    }

    @GetMapping("/preview")
    public MailingPreviewDto preview(
            @RequestParam Long concertId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String audience,
            @RequestParam(required = false) Long sessionId
    ) {
        return mailingService.preview(concertId, kind, audience, sessionId);
    }

    @PostMapping
    public MailingDto send(@RequestBody @Valid SendMailingRequest request) {
        return mailingService.send(request);
    }
}
