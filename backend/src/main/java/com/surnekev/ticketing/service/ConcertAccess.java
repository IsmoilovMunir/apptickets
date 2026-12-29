package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import com.surnekev.ticketing.repository.AdminUserRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConcertAccess {

    private final AdminUserRepository adminUserRepository;
    private final ConcertRepository concertRepository;
    private final TicketRepository ticketRepository;
    private final ReservationRepository reservationRepository;

    @Transactional(readOnly = true)
    public AdminUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Нужна авторизация");
        }
        return adminUserRepository.findWithOrganizerByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Пользователь не найден"));
    }

    public boolean isPlatformStaff(AdminUser user) {
        Set<AdminRole> roles = user.getRoles() == null ? Set.of() : user.getRoles();
        return roles.contains(AdminRole.ADMIN) || roles.contains(AdminRole.MANAGER);
    }

    public boolean canCheckIn(AdminUser user) {
        Set<AdminRole> roles = user.getRoles() == null ? Set.of() : user.getRoles();
        return roles.contains(AdminRole.ADMIN)
                || roles.contains(AdminRole.MANAGER)
                || roles.contains(AdminRole.CHECKIN)
                || roles.contains(AdminRole.ORGANIZER);
    }

    @Transactional(readOnly = true)
    public AdminUser requireCheckinUser() {
        AdminUser user = currentUser();
        if (!canCheckIn(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к проверке билетов");
        }
        if (!isPlatformStaff(user) && user.getOrganizer() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись не привязана к организатору");
        }
        return user;
    }

    public boolean canCheckInConcert(AdminUser user, Concert concert) {
        if (concert == null) {
            return false;
        }
        if (isPlatformStaff(user)) {
            return true;
        }
        return user.getOrganizer() != null
                && concert.getOrganizer() != null
                && user.getOrganizer().getId().equals(concert.getOrganizer().getId());
    }

    /**
     * Идентификатор организатора, если текущий пользователь видит только свои мероприятия.
     * Для администратора и менеджера платформы возвращает null.
     */
    @Transactional(readOnly = true)
    public Long scopedOrganizerId() {
        AdminUser user = currentUser();
        if (isPlatformStaff(user)) {
            return null;
        }
        Set<AdminRole> roles = user.getRoles() == null ? Set.of() : user.getRoles();
        if (!roles.contains(AdminRole.ORGANIZER)) {
            return null;
        }
        if (user.getOrganizer() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись организатора не привязана");
        }
        return user.getOrganizer().getId();
    }

    @Transactional(readOnly = true)
    public void assertCanManage(Long concertId) {
        Long scoped = scopedOrganizerId();
        if (scoped == null || concertId == null) {
            return;
        }
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(() -> new IllegalArgumentException("Concert not found"));
        if (concert.getOrganizer() == null || !scoped.equals(concert.getOrganizer().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этому мероприятию");
        }
    }

    @Transactional(readOnly = true)
    public void assertCanManageTicket(UUID ticketId) {
        if (scopedOrganizerId() == null) {
            return;
        }
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Ticket not found"));
        Seat seat = ticket.getSeat();
        if (seat == null || seat.getConcert() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этому билету");
        }
        assertCanManage(seat.getConcert().getId());
    }

    @Transactional(readOnly = true)
    public void assertCanManageReservationOrTicket(UUID id) {
        if (scopedOrganizerId() == null) {
            return;
        }
        if (reservationRepository.existsById(id)) {
            Reservation reservation = reservationRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
            if (reservation.getConcert() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этой брони");
            }
            assertCanManage(reservation.getConcert().getId());
            return;
        }
        assertCanManageTicket(id);
    }

    public boolean ticketBelongsToOrganizer(Ticket ticket, Long organizerId) {
        if (ticket.getSeat() == null || ticket.getSeat().getConcert() == null) {
            return false;
        }
        var organizer = ticket.getSeat().getConcert().getOrganizer();
        return organizer != null && organizerId.equals(organizer.getId());
    }
}
