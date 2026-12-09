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

    long countByStatus(TicketStatus status);

    long countByReservationId(UUID reservationId);

    java.util.List<Ticket> findAllByReservationId(UUID reservationId);

    java.util.List<Ticket> findAllByStatus(TicketStatus status);

    @EntityGraph(attributePaths = {"reservation", "seat", "seat.category"})
    Optional<Ticket> findDetailedById(UUID id);

    @EntityGraph(attributePaths = {"reservation", "reservation.concert", "seat", "seat.category"})
    java.util.List<Ticket> findAllByIdIn(java.util.Collection<UUID> ids);

    java.util.List<Ticket> findAllByBuyerPhoneContainingIgnoreCase(String phone);

    java.util.List<Ticket> findAllByBuyerNameContainingIgnoreCase(String name);

    boolean existsBySeat_Id(Long seatId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Ticket t
            set t.seat = null
            where t.seat.id = :seatId
              and t.status = com.surnekev.ticketing.domain.TicketStatus.CANCELLED
            """)
    int detachCancelledFromSeat(@Param("seatId") Long seatId);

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

