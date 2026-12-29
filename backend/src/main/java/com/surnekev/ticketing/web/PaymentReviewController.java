package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.PaymentDto;
import com.surnekev.ticketing.dto.PaymentReviewDto;
import com.surnekev.ticketing.service.PaymentReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PaymentReviewController {

    private final PaymentReviewService paymentReviewService;

    @GetMapping("/api/admin/payment-reviews")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public List<PaymentReviewDto> queue() {
        return paymentReviewService.queue();
    }

    @GetMapping("/api/admin/payment-reviews/count")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public Map<String, Long> count() {
        return Map.of("count", paymentReviewService.pendingCount());
    }

    @PostMapping("/api/admin/reservations/{id}/payment/bank-match")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public PaymentDto markBankMatched(@PathVariable UUID id) {
        return paymentReviewService.markBankMatched(id);
    }
}
