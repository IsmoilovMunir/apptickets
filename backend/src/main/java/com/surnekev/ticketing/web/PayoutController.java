package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.CreatePayoutRequest;
import com.surnekev.ticketing.dto.OrganizerFeeRequest;
import com.surnekev.ticketing.dto.PayoutReportDto;
import com.surnekev.ticketing.service.PayoutService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/payouts")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class PayoutController {

    private final PayoutService payoutService;

    @GetMapping
    public PayoutReportDto report(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return payoutService.report(from, to);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PayoutReportDto.PayoutDto create(@RequestBody @Valid CreatePayoutRequest request) {
        return payoutService.create(request);
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PayoutReportDto.PayoutDto pay(@PathVariable Long id) {
        return payoutService.markPaid(id);
    }

    @PutMapping("/fee")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void fee(@RequestBody @Valid OrganizerFeeRequest request) {
        payoutService.updateFee(request.organizerId(), request.feePercent());
    }
}
