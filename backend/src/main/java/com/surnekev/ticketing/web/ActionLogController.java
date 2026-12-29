package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.ActionLogDto;
import com.surnekev.ticketing.service.ActionLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/action-log")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class ActionLogController {

    private final ActionLogService actionLogService;

    @GetMapping
    public List<ActionLogDto> list(
            @RequestParam(required = false) Long concertId,
            @RequestParam(required = false) String action
    ) {
        return actionLogService.list(concertId, action);
    }
}
