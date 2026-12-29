package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.ActionKind;
import com.surnekev.ticketing.domain.ActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ActionLogRepository extends JpaRepository<ActionLog, Long> {

    List<ActionLog> findTop200ByOrderByCreatedAtDesc();

    List<ActionLog> findTop200ByConcertIdOrderByCreatedAtDesc(Long concertId);

    List<ActionLog> findTop200ByActionOrderByCreatedAtDesc(ActionKind action);

    List<ActionLog> findTop200ByConcertIdAndActionOrderByCreatedAtDesc(Long concertId, ActionKind action);

    List<ActionLog> findTop200ByConcertIdInOrderByCreatedAtDesc(Collection<Long> concertIds);
}
