package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.SchemeRequest;
import com.surnekev.ticketing.domain.SchemeRequestStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SchemeRequestRepository extends JpaRepository<SchemeRequest, Long> {

    @EntityGraph(attributePaths = {"organizer", "concert", "scheme"})
    List<SchemeRequest> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"organizer", "concert", "scheme"})
    List<SchemeRequest> findByOrganizerIdOrderByCreatedAtDesc(Long organizerId);

    @EntityGraph(attributePaths = {"organizer", "concert", "scheme"})
    List<SchemeRequest> findByCreatedByOrderByCreatedAtDesc(String createdBy);

    @EntityGraph(attributePaths = {"organizer", "concert", "scheme"})
    Optional<SchemeRequest> findDetailedById(Long id);

    long countByStatus(SchemeRequestStatus status);
}
