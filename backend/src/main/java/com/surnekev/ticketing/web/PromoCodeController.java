package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.PromoCodeDto;
import com.surnekev.ticketing.dto.PromoCodeRequest;
import com.surnekev.ticketing.dto.PromoPreviewDto;
import com.surnekev.ticketing.dto.PromoPreviewRequest;
import com.surnekev.ticketing.service.PromoCodeService;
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
@RequestMapping("/api/promo-codes")
@RequiredArgsConstructor
public class PromoCodeController {

    private final PromoCodeService promoCodeService;

    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<PromoCodeDto> list() {
        return promoCodeService.list();
    }

    @PostMapping("/admin")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PromoCodeDto create(@RequestBody @Valid PromoCodeRequest request) {
        return promoCodeService.create(request);
    }

    @PutMapping("/admin/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PromoCodeDto update(@PathVariable Long id, @RequestBody PromoCodeRequest request) {
        return promoCodeService.update(id, request);
    }

    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void delete(@PathVariable Long id) {
        promoCodeService.delete(id);
    }

    @PostMapping("/preview")
    public PromoPreviewDto preview(@RequestBody @Valid PromoPreviewRequest request) {
        return promoCodeService.preview(request);
    }
}
