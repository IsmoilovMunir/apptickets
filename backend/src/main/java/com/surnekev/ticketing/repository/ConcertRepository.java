package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.Concert;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConcertRepository extends JpaRepository<Concert, Long> {

    Optional<Concert> findFirstByOrderByConcertDateAsc();

    Optional<Concert> findFirstByOrganizerIdOrderByConcertDateAsc(Long organizerId);

    List<Concert> findByOrganizerIdOrderByConcertDateDesc(Long organizerId);

    List<Concert> findByVenueIdOrderByConcertDateDesc(Long venueId);

    List<Concert> findByVenueIdAndOrganizerIdOrderByConcertDateDesc(Long venueId, Long organizerId);

    long countByVenueId(Long venueId);

    long countByVenueIdAndOrganizerId(Long venueId, Long organizerId);

    Optional<Concert> findBySlug(String slug);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Concert c where c.id = :id")
    Optional<Concert> findByIdForUpdate(@Param("id") Long id);
}

