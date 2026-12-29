package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.ActionKind;
import com.surnekev.ticketing.domain.ActionLog;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.dto.ActionLogDto;
import com.surnekev.ticketing.repository.ActionLogRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ActionLogService {

    private final ActionLogRepository actionLogRepository;
    private final ConcertRepository concertRepository;
    private final ConcertAccess concertAccess;

    public String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())
                || !StringUtils.hasText(authentication.getName())) {
            return "система";
        }
        return authentication.getName();
    }

    @Transactional
    public void record(String actor, ActionKind action, Concert concert, String targetType, String targetId, String details) {
        actionLogRepository.save(ActionLog.builder()
                .actor(StringUtils.hasText(actor) ? actor.trim() : currentActor())
                .action(action)
                .concertId(concert == null ? null : concert.getId())
                .concertTitle(concert == null ? null : concert.getTitle())
                .targetType(targetType)
                .targetId(targetId)
                .details(details)
                .createdAt(Instant.now())
                .build());
    }

    @Transactional(readOnly = true)
    public List<ActionLogDto> list(Long concertId, String action) {
        ActionKind kind = parse(action);
        Long scopedOrganizerId = concertAccess.scopedOrganizerId();
        List<ActionLog> rows;
        if (concertId != null) {
            concertAccess.assertCanManage(concertId);
            rows = kind == null
                    ? actionLogRepository.findTop200ByConcertIdOrderByCreatedAtDesc(concertId)
                    : actionLogRepository.findTop200ByConcertIdAndActionOrderByCreatedAtDesc(concertId, kind);
        } else if (scopedOrganizerId != null) {
            List<Long> concertIds = concertRepository.findByOrganizerIdOrderByConcertDateDesc(scopedOrganizerId).stream()
                    .map(Concert::getId)
                    .toList();
            rows = concertIds.isEmpty()
                    ? List.of()
                    : actionLogRepository.findTop200ByConcertIdInOrderByCreatedAtDesc(concertIds);
            if (kind != null) {
                rows = rows.stream().filter(item -> item.getAction() == kind).toList();
            }
        } else if (kind != null) {
            rows = actionLogRepository.findTop200ByActionOrderByCreatedAtDesc(kind);
        } else {
            rows = actionLogRepository.findTop200ByOrderByCreatedAtDesc();
        }
        return rows.stream().map(this::toDto).toList();
    }

    private ActionKind parse(String action) {
        if (!StringUtils.hasText(action)) {
            return null;
        }
        try {
            return ActionKind.valueOf(action.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный тип действия");
        }
    }

    private ActionLogDto toDto(ActionLog log) {
        return new ActionLogDto(
                log.getId(),
                log.getActor(),
                log.getAction().name(),
                log.getConcertId(),
                log.getConcertTitle(),
                log.getTargetType(),
                log.getTargetId(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
