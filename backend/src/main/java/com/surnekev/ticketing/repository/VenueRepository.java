package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.Venue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VenueRepository extends JpaRepository<Venue, Long> {

    List<Venue> findAllByOrderByNameAsc();

    Optional<Venue> findByNameIgnoreCase(String name);
}
