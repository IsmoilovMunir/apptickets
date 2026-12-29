package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.MarkPaymentRequest;
import com.surnekev.ticketing.dto.PaymentDto;
import com.surnekev.ticketing.service.PaymentReceiptService;
import com.surnekev.ticketing.service.PaymentService;
import com.surnekev.ticketing.service.QrCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentReceiptService paymentReceiptService;
    private final QrCodeService qrCodeService;

    @GetMapping("/api/reservations/{id}/payment/tips-qr")
    public ResponseEntity<byte[]> tipsQr(@PathVariable UUID id) {
        byte[] png = qrCodeService.generatePng(paymentService.publicTipsLink(id));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.IMAGE_PNG)
                .body(png);
    }

    @GetMapping("/api/reservations/{id}/payment")
    public PaymentDto publicPayment(@PathVariable UUID id) {
        return paymentService.publicPayment(id);
    }

    @PostMapping("/api/reservations/{id}/payment")
    public PaymentDto startOnline(@PathVariable UUID id) {
        return paymentService.startOnline(id);
    }

    @PostMapping(value = "/api/reservations/{id}/payment/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PaymentDto uploadReceipt(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        return paymentReceiptService.uploadPublic(id, file);
    }

    @GetMapping("/api/admin/reservations/{id}/payment")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public PaymentDto adminPayment(@PathVariable UUID id) {
        return paymentService.adminPayment(id);
    }

    @PostMapping("/api/admin/reservations/{id}/payment")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public PaymentDto markPaid(@PathVariable UUID id, @RequestBody(required = false) MarkPaymentRequest request) {
        String method = request == null ? null : request.method();
        String reference = request == null ? null : request.reference();
        return paymentService.markPaid(id, method, reference);
    }

    @GetMapping("/api/admin/reservations/{id}/payment/receipt")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
    public ResponseEntity<Resource> adminReceipt(@PathVariable UUID id) {
        PaymentReceiptService.ReceiptFile file = paymentReceiptService.adminFile(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"receipt\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }
}
