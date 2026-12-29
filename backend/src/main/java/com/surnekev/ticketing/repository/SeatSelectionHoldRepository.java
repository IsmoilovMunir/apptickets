package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.SeatSelectionHold;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface SeatSelectionHoldRepository extends JpaRepository<SeatSelectionHold, Long> {

    List<SeatSelectionHold> findByHoldToken(String holdToken);

    List<SeatSelectionHold> findByConcertIdAndHoldToken(Long concertId, String holdToken);

    List<SeatSelectionHold> findBySeatIdIn(Collection<Long> seatIds);

    List<SeatSelectionHold> findByExpiresAtBefore(Instant moment);

    List<SeatSelectionHold> findByConcertId(Long concertId);
}
