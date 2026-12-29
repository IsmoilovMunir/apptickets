package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.domain.TicketStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Optional<Ticket> findByTicketToken(String ticketToken);

    @EntityGraph(attributePaths = {"seat", "seat.concert", "seat.concert.organizer", "seat.session", "reservation", "reservation.concert", "reservation.session"})
    @Query("select t from Ticket t where t.ticketToken = :ticketToken")
    Optional<Ticket> findForCheckinByTicketToken(@Param("ticketToken") String ticketToken);

    long countByStatus(TicketStatus status);

    long countByReservationId(UUID reservationId);

    java.util.List<Ticket> findAllByReservationId(UUID reservationId);

    java.util.List<Ticket> findAllByStatus(TicketStatus status);

    @EntityGraph(attributePaths = {"reservation", "reservation.concert", "seat", "seat.category", "seat.concert"})
    Optional<Ticket> findDetailedById(UUID id);

    @EntityGraph(attributePaths = {"reservation", "reservation.concert", "seat", "seat.category"})
    java.util.List<Ticket> findAllByIdIn(java.util.Collection<UUID> ids);

    java.util.List<Ticket> findAllByBuyerPhoneContainingIgnoreCase(String phone);

    java.util.List<Ticket> findAllByBuyerNameContainingIgnoreCase(String name);

    boolean existsBySeat_Id(Long seatId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM tickets
            WHERE seat_id IN (SELECT id FROM seats WHERE concert_id = :concertId)
               OR reservation_id IN (SELECT id FROM reservations WHERE concert_id = :concertId)
            """, nativeQuery = true)
    int deleteByConcertId(@Param("concertId") Long concertId);

    @Query("""
            select count(t)
            from Ticket t
            where t.seat.id in :seatIds
              and t.status in (com.surnekev.ticketing.domain.TicketStatus.SOLD,
                               com.surnekev.ticketing.domain.TicketStatus.USED)
            """)
    long countActiveBySeatIds(@Param("seatIds") java.util.Collection<Long> seatIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Ticket t
            set t.seat = null
            where t.seat.id = :seatId
              and t.status = com.surnekev.ticketing.domain.TicketStatus.CANCELLED
            """)
    int detachCancelledFromSeat(@Param("seatId") Long seatId);

    @Query("""
            select t.status, count(t)
            from Ticket t
            join t.seat s
            where s.concert.id = :concertId
              and t.status in (com.surnekev.ticketing.domain.TicketStatus.SOLD,
                               com.surnekev.ticketing.domain.TicketStatus.USED)
              and (
                    :sessionId is null
                    or s.session.id = :sessionId
                    or (s.session is null and :includeUnassigned = true)
                  )
            group by t.status
            """)
    java.util.List<Object[]> countCheckinByStatus(@Param("concertId") Long concertId,
                                                  @Param("sessionId") Long sessionId,
                                                  @Param("includeUnassigned") boolean includeUnassigned);

    @Query("""
            select t.checkedInAt
            from Ticket t
            join t.seat s
            where s.concert.id = :concertId
              and t.status = com.surnekev.ticketing.domain.TicketStatus.USED
              and t.checkedInAt is not null
              and (
                    :sessionId is null
                    or s.session.id = :sessionId
                    or (s.session is null and :includeUnassigned = true)
                  )
            """)
    java.util.List<java.time.Instant> findCheckinTimes(@Param("concertId") Long concertId,
                                                      @Param("sessionId") Long sessionId,
                                                      @Param("includeUnassigned") boolean includeUnassigned);

    @Query("""
            select s.concert.organizer.id, count(t), coalesce(sum(
                case
                    when s.priceOverrideCents is not null then s.priceOverrideCents
                    when s.category is not null then s.category.priceCents
                    else 0
                end
            ), 0)
            from Ticket t
            join t.seat s
            where s.concert.organizer is not null
              and t.status in (com.surnekev.ticketing.domain.TicketStatus.SOLD,
                               com.surnekev.ticketing.domain.TicketStatus.USED)
            group by s.concert.organizer.id
            """)
    java.util.List<Object[]> salesByOrganizer();

    @Query("""
            select s.concert.id, count(t), coalesce(sum(
                case
                    when s.priceOverrideCents is not null then s.priceOverrideCents
                    when s.category is not null then s.category.priceCents
                    else 0
                end
            ), 0)
            from Ticket t
            join t.seat s
            where s.concert.organizer.id = :organizerId
              and t.status in (com.surnekev.ticketing.domain.TicketStatus.SOLD,
                               com.surnekev.ticketing.domain.TicketStatus.USED)
            group by s.concert.id
            """)
    java.util.List<Object[]> salesByConcertForOrganizer(@Param("organizerId") Long organizerId);
}

