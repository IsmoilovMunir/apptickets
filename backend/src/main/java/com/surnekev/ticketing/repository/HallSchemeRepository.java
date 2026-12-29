package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HallSchemeRepository extends JpaRepository<HallScheme, Long> {

    List<HallScheme> findAllByOrderByUpdatedAtDesc();

    List<HallScheme> findByStatusOrderByUpdatedAtDesc(HallSchemeStatus status);

    List<HallScheme> findByVenueIdOrderByUpdatedAtDesc(Long venueId);

    long countByVenueId(Long venueId);
}
