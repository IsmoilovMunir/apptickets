package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.Organizer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizerRepository extends JpaRepository<Organizer, Long> {
}
