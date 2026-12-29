package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.CheckinLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CheckinLogRepository extends JpaRepository<CheckinLog, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM checkin_logs
            WHERE ticket_id IN (
                SELECT t.id
                FROM tickets t
                LEFT JOIN seats s ON s.id = t.seat_id
                LEFT JOIN reservations r ON r.id = t.reservation_id
                WHERE s.concert_id = :concertId
                   OR r.concert_id = :concertId
            )
            """, nativeQuery = true)
    int deleteByConcertId(@Param("concertId") Long concertId);
}

