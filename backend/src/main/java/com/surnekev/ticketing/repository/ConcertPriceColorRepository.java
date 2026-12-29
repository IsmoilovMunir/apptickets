package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.ConcertPriceColor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ConcertPriceColorRepository extends JpaRepository<ConcertPriceColor, Long> {

    List<ConcertPriceColor> findByConcertIdOrderByPriceCentsDesc(Long concertId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO concert_price_colors (concert_id, price_cents, color_hex)
            VALUES (:concertId, :priceCents, :colorHex)
            ON CONFLICT (concert_id, price_cents)
            DO UPDATE SET color_hex = EXCLUDED.color_hex
            """, nativeQuery = true)
    void upsert(@Param("concertId") Long concertId,
                @Param("priceCents") Integer priceCents,
                @Param("colorHex") String colorHex);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ConcertPriceColor c where c.concertId = :concertId and c.priceCents not in :priceCents")
    void deleteMissing(@Param("concertId") Long concertId, @Param("priceCents") Collection<Integer> priceCents);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ConcertPriceColor c where c.concertId = :concertId")
    void deleteByConcertId(@Param("concertId") Long concertId);
}
