package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.Concert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConcertRepository extends JpaRepository<Concert, Long> {

    Optional<Concert> findFirstByOrderByConcertDateAsc();

    Optional<Concert> findFirstByOrganizerIdOrderByConcertDateAsc(Long organizerId);

    List<Concert> findByOrganizerIdOrderByConcertDateDesc(Long organizerId);

    Optional<Concert> findBySlug(String slug);
}

