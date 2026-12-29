package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.PayoutCardDto;
import com.surnekev.ticketing.dto.UpdatePayoutCardRequest;
import com.surnekev.ticketing.service.ConcertAccess;
import com.surnekev.ticketing.service.OrganizerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/payout-card")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ORGANIZER')")
public class PayoutCardController {

    private final ConcertAccess concertAccess;
    private final OrganizerService organizerService;

    @GetMapping
    public PayoutCardDto get() {
        return organizerService.currentPayoutCard(requireOrganizerId());
    }

    @PutMapping
    public PayoutCardDto update(@RequestBody @Valid UpdatePayoutCardRequest request) {
        return organizerService.updatePayoutCard(requireOrganizerId(), request);
    }

    private Long requireOrganizerId() {
        Long organizerId = concertAccess.scopedOrganizerId();
        if (organizerId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Карту оплаты меняет организатор");
        }
        return organizerId;
    }
}
