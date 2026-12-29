package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.AdminOverviewDto;
import com.surnekev.ticketing.service.AdminOverviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/overview")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class AdminOverviewController {

    private final AdminOverviewService overviewService;

    @GetMapping
    public AdminOverviewDto overview() {
        return overviewService.overview();
    }
}
