package com.surnekev.ticketing.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeatSelectionHoldExpirationJob {

    private final SeatSelectionHoldService selectionHoldService;

    @Scheduled(fixedDelayString = "PT5S")
    public void releaseExpiredSelectionHolds() {
        try {
            selectionHoldService.releaseExpiredHolds();
        } catch (Exception ex) {
            log.warn("Failed to release expired selection holds: {}", ex.getMessage());
        }
    }
}
