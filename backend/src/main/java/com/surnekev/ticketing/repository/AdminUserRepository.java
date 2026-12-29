package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.AdminUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminUserRepository extends JpaRepository<AdminUser, UUID> {

    Optional<AdminUser> findByUsernameIgnoreCase(String username);

    Optional<AdminUser> findByTelegramChatId(String telegramChatId);

    @Query("select u from AdminUser u left join fetch u.organizer where lower(u.username) = lower(:username)")
    Optional<AdminUser> findWithOrganizerByUsername(@Param("username") String username);

    @Query("select u from AdminUser u join fetch u.organizer where u.organizer is not null")
    List<AdminUser> findAllWithOrganizer();

    @Query("select distinct u from AdminUser u left join fetch u.organizer")
    List<AdminUser> findAllWithOptionalOrganizer();

    @Query("select u from AdminUser u join fetch u.organizer where u.organizer.id = :organizerId")
    List<AdminUser> findByOrganizerId(@Param("organizerId") Long organizerId);
}

