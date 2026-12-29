package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.SelectionHoldRequest;
import com.surnekev.ticketing.dto.SelectionHoldResponse;
import com.surnekev.ticketing.service.SeatSelectionHoldService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/concerts/{concertId}/selection-holds")
@RequiredArgsConstructor
public class SelectionHoldController {

    private final SeatSelectionHoldService selectionHoldService;

    @PostMapping
    public SelectionHoldResponse sync(@PathVariable Long concertId,
                                      @RequestBody @Valid SelectionHoldRequest request) {
        return selectionHoldService.sync(concertId, request);
    }

    @GetMapping
    public SelectionHoldResponse current(@PathVariable Long concertId,
                                         @RequestParam String holdToken,
                                         @RequestParam(value = "sessionId", required = false) Long sessionId) {
        return selectionHoldService.current(concertId, holdToken, sessionId);
    }

    @DeleteMapping
    public void release(@PathVariable Long concertId,
                        @RequestParam String holdToken) {
        selectionHoldService.release(concertId, holdToken);
    }
}
