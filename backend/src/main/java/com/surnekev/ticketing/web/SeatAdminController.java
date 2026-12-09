package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.AddCategorySeatsRequest;
import com.surnekev.ticketing.dto.AssignSeatCategoryRequest;
import com.surnekev.ticketing.dto.BulkCreateSeatsRequest;
import com.surnekev.ticketing.dto.CreateSeatCategoryRequest;
import com.surnekev.ticketing.dto.SeatCategoryDto;
import com.surnekev.ticketing.dto.SeatCategoryUpdateRequest;
import com.surnekev.ticketing.dto.RestaurantTablesRequest;
import com.surnekev.ticketing.dto.SeatPriceOverrideRequest;
import com.surnekev.ticketing.dto.SeatTableAssignmentDto;
import com.surnekev.ticketing.dto.SimpleCreateSeatsRequest;
import com.surnekev.ticketing.service.SeatAdminService;
import com.surnekev.ticketing.service.SeatAdminService.RestaurantTablesCreated;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/seat-config")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','ORGANIZER')")
public class SeatAdminController {

    private final SeatAdminService seatAdminService;

    @GetMapping("/categories")
    public List<SeatCategoryDto> listCategories() {
        return seatAdminService.listCategories();
    }

    @PostMapping("/categories")
    public SeatCategoryDto createCategory(@RequestBody @Valid CreateSeatCategoryRequest request) {
        return seatAdminService.createCategory(request);
    }

    @PutMapping("/categories/{id}")
    public SeatCategoryDto updateCategory(@PathVariable Long id,
                                          @RequestBody @Valid SeatCategoryUpdateRequest request) {
        return seatAdminService.updateCategory(id, request);
    }

    @GetMapping("/tables")
    public List<SeatTableAssignmentDto> listTables(@RequestParam(value = "concertId", required = false) Long concertId) {
        return seatAdminService.listTableAssignments(concertId);
    }

    @PostMapping("/tables/assign-category")
    public void assignCategory(@RequestBody @Valid AssignSeatCategoryRequest request) {
        seatAdminService.assignCategoryToTables(request);
    }

    @PostMapping("/tables/override-price")
    public void overridePrice(@RequestBody @Valid SeatPriceOverrideRequest request) {
        seatAdminService.applyPriceOverride(request);
    }

    @PostMapping("/seats/bulk-create")
    public ResponseEntity<Map<String, Object>> bulkCreateSeats(
            @RequestBody @Valid BulkCreateSeatsRequest request) {
        int createdCount = seatAdminService.bulkCreateSeats(request);
        return ResponseEntity.ok(
                Map.of("created", createdCount, "message", "Seats created successfully")
        );
    }

    @PostMapping("/seats/simple-create")
    public ResponseEntity<Map<String, Object>> simpleCreateSeats(
            @RequestBody @Valid SimpleCreateSeatsRequest request) {
        int createdCount = seatAdminService.simpleCreateSeats(request);
        return ResponseEntity.ok(
                Map.of("created", createdCount, "message", "Seats created successfully")
        );
    }

    @PostMapping("/seats/restaurant-tables")
    public RestaurantTablesCreated addRestaurantTables(
            @RequestBody @Valid RestaurantTablesRequest request) {
        return seatAdminService.addRestaurantTables(request);
    }

    @PostMapping("/seats/add-category")
    public ResponseEntity<Map<String, Object>> addCategorySeats(
            @RequestBody @Valid AddCategorySeatsRequest request) {
        int createdCount = seatAdminService.addCategorySeats(request);
        return ResponseEntity.ok(
                Map.of("created", createdCount, "message", "Seats added successfully")
        );
    }

    @DeleteMapping("/seats/{seatId}")
    public ResponseEntity<?> deleteSeat(@PathVariable Long seatId) {
        try {
            seatAdminService.deleteSeat(seatId);
            return ResponseEntity.ok(Map.of("message", "Seat deleted successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}

