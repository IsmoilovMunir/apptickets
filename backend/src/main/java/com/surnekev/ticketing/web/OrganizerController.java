package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.CreateOrganizerRequest;
import com.surnekev.ticketing.dto.CreateOrganizerStaffRequest;
import com.surnekev.ticketing.dto.OrganizerSummaryDto;
import com.surnekev.ticketing.dto.UpdateOrganizerRequest;
import com.surnekev.ticketing.dto.UpdatePaymentAccessRequest;
import com.surnekev.ticketing.service.OrganizerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/organizers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class OrganizerController {

    private final OrganizerService organizerService;

    @GetMapping
    public List<OrganizerSummaryDto> list() {
        return organizerService.list();
    }

    @GetMapping("/{id}")
    public OrganizerSummaryDto get(@PathVariable Long id) {
        return organizerService.get(id);
    }

    @PostMapping
    public OrganizerSummaryDto register(@RequestBody @Valid CreateOrganizerRequest request) {
        return organizerService.register(request);
    }

    @PutMapping("/{id}")
    public OrganizerSummaryDto update(@PathVariable Long id, @RequestBody @Valid UpdateOrganizerRequest request) {
        return organizerService.update(id, request);
    }

    @PutMapping("/{id}/payment-access")
    public OrganizerSummaryDto updatePaymentAccess(@PathVariable Long id, @RequestBody UpdatePaymentAccessRequest request) {
        return organizerService.updatePaymentAccess(id, request);
    }

    @PostMapping("/{id}/staff")
    public OrganizerSummaryDto addStaff(@PathVariable Long id, @RequestBody @Valid CreateOrganizerStaffRequest request) {
        return organizerService.addStaff(id, request);
    }
}
