package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    List<Reservation> findByConcertId(Long concertId);

    List<Reservation> findByStatusAndExpiresAtBefore(ReservationStatus status, Instant cutoff);

    List<Reservation> findByStatusInAndExpiresAtBefore(Iterable<ReservationStatus> statuses, Instant cutoff);

    Optional<Reservation> findByIdAndStatus(UUID id, ReservationStatus status);

    List<Reservation> findByPaymentStatus(PaymentStatus paymentStatus);

    @Query(value = "SELECT COUNT(*) FROM reservations WHERE promo_code_id = :promoCodeId", nativeQuery = true)
    long countByPromoCodeId(@Param("promoCodeId") Long promoCodeId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM reservation_seats
            WHERE reservation_id IN (SELECT id FROM reservations WHERE concert_id = :concertId)
               OR seat_id IN (SELECT id FROM seats WHERE concert_id = :concertId)
            """, nativeQuery = true)
    int deleteSeatLinksByConcertId(@Param("concertId") Long concertId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM reservations WHERE concert_id = :concertId", nativeQuery = true)
    int deleteByConcertId(@Param("concertId") Long concertId);

    @Query("select r from Reservation r join r.seats s where s.id = :seatId and r.status = :status")
    List<Reservation> findBySeatIdAndStatus(@Param("seatId") Long seatId, @Param("status") ReservationStatus status);
}
