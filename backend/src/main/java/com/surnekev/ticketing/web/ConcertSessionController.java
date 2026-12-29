package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.ConcertSessionDto;
import com.surnekev.ticketing.dto.SaveConcertSessionRequest;
import com.surnekev.ticketing.service.ConcertSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/concerts/{concertId}/sessions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class ConcertSessionController {

    private final ConcertSessionService concertSessionService;

    @GetMapping
    public List<ConcertSessionDto> list(@PathVariable Long concertId) {
        return concertSessionService.listManaged(concertId);
    }

    @PostMapping
    public ConcertSessionDto create(@PathVariable Long concertId,
                                    @RequestBody @Valid SaveConcertSessionRequest request) {
        return concertSessionService.create(concertId, request);
    }

    @PutMapping("/{sessionId}")
    public ConcertSessionDto update(@PathVariable Long concertId,
                                    @PathVariable Long sessionId,
                                    @RequestBody @Valid SaveConcertSessionRequest request) {
        return concertSessionService.update(concertId, sessionId, request);
    }

    @DeleteMapping("/{sessionId}")
    public void delete(@PathVariable Long concertId, @PathVariable Long sessionId) {
        concertSessionService.delete(concertId, sessionId);
    }
}
