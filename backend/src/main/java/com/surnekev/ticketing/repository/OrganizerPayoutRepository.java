package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.OrganizerPayout;
import com.surnekev.ticketing.domain.PayoutStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrganizerPayoutRepository extends JpaRepository<OrganizerPayout, Long> {

    List<OrganizerPayout> findAllByOrderByCreatedAtDesc();

    List<OrganizerPayout> findByOrganizerIdOrderByCreatedAtDesc(Long organizerId);

    List<OrganizerPayout> findByOrganizerIdAndStatus(Long organizerId, PayoutStatus status);
}
