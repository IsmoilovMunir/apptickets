package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.ConcertSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConcertSessionRepository extends JpaRepository<ConcertSession, Long> {

    List<ConcertSession> findByConcertIdOrderByStartsAtAscIdAsc(Long concertId);

    Optional<ConcertSession> findByIdAndConcertId(Long id, Long concertId);

    long countByConcertId(Long concertId);
}
