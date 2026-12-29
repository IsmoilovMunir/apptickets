package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.BuyerMailingRecipient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BuyerMailingRecipientRepository extends JpaRepository<BuyerMailingRecipient, Long> {

    List<BuyerMailingRecipient> findByMailingIdOrderByIdAsc(Long mailingId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM buyer_mailing_recipients
            WHERE mailing_id IN (SELECT id FROM buyer_mailings WHERE concert_id = :concertId)
            """, nativeQuery = true)
    int deleteByConcertId(@Param("concertId") Long concertId);
}
