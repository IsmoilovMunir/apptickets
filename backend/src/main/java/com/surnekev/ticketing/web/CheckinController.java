package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.CheckinEventDto;
import com.surnekev.ticketing.dto.CheckinRequest;
import com.surnekev.ticketing.dto.CheckinResponse;
import com.surnekev.ticketing.dto.CheckinStatsDto;
import com.surnekev.ticketing.service.CheckinService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/checkin")
@RequiredArgsConstructor
public class CheckinController {

    private final CheckinService checkinService;

    @GetMapping("/events")
    public List<CheckinEventDto> events() {
        return checkinService.listEvents();
    }

    @GetMapping("/stats")
    public CheckinStatsDto stats(@RequestParam Long concertId, @RequestParam(required = false) Long sessionId) {
        return checkinService.stats(concertId, sessionId);
    }

    @PostMapping("/preview")
    public CheckinResponse previewCheckIn(@RequestBody @Valid CheckinRequest request) {
        return checkinService.preview(request.ticketToken(), request.concertId(), request.sessionId());
    }

    @PostMapping
    public CheckinResponse checkIn(@RequestBody @Valid CheckinRequest request, Authentication authentication) {
        String operator = authentication != null ? authentication.getName() : "unknown";
        return checkinService.checkIn(request.ticketToken(), request.concertId(), request.sessionId(), operator);
    }
}
