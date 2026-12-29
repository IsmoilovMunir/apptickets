package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.VenueDetailDto;
import com.surnekev.ticketing.dto.VenueDto;
import com.surnekev.ticketing.dto.VenueRequest;
import com.surnekev.ticketing.service.VenueService;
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
@RequestMapping("/api/admin/venues")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class VenueController {

    private final VenueService venueService;

    @GetMapping
    public List<VenueDto> list() {
        return venueService.list();
    }

    @GetMapping("/{id}")
    public VenueDetailDto get(@PathVariable Long id) {
        return venueService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public VenueDto create(@RequestBody @Valid VenueRequest request) {
        return venueService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public VenueDto update(@PathVariable Long id, @RequestBody @Valid VenueRequest request) {
        return venueService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void delete(@PathVariable Long id) {
        venueService.delete(id);
    }
}
