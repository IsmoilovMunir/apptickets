package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.BuyerMailing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BuyerMailingRepository extends JpaRepository<BuyerMailing, Long> {

    List<BuyerMailing> findAllByOrderByCreatedAtDesc();

    List<BuyerMailing> findByConcertIdOrderByCreatedAtDesc(Long concertId);

    List<BuyerMailing> findByConcertOrganizerIdOrderByCreatedAtDesc(Long organizerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM buyer_mailings WHERE concert_id = :concertId", nativeQuery = true)
    int deleteByConcertId(@Param("concertId") Long concertId);
}
