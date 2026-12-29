package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.dto.CreateAdminUserRequest;
import com.surnekev.ticketing.dto.UpdateAdminUserRequest;
import com.surnekev.ticketing.repository.AdminUserRepository;
import com.surnekev.ticketing.repository.OrganizerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.surnekev.ticketing.dto.AdminUserDto;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserService implements UserDetailsService {

    private final AdminUserRepository adminUserRepository;
    private final OrganizerRepository organizerRepository;
    private final PasswordEncoder passwordEncoder;
    private final TelegramService telegramService;

    @Value("${admin.default-password:}")
    private String defaultAdminPassword;

    public void ensureDefaultAdmin() {
        adminUserRepository.findByUsernameIgnoreCase("admin").orElseGet(() -> {
            // Если пароль не задан через переменную окружения, не создаем дефолтного админа
            if (defaultAdminPassword == null || defaultAdminPassword.isBlank()) {
                log.warn("ADMIN_DEFAULT_PASSWORD не задан. Дефолтный админ не будет создан. " +
                        "Создайте пользователя вручную через базу данных.");
                return null;
            }
            
            AdminUser admin = AdminUser.builder()
                    .username("admin")
                    .passwordHash(passwordEncoder.encode(defaultAdminPassword))
                    .roles(Set.of(AdminRole.ADMIN, AdminRole.MANAGER, AdminRole.CHECKIN))
                    .enabled(true)
                    .createdAt(Instant.now())
                    .build();
            AdminUser savedAdmin = adminUserRepository.save(admin);
            
            log.info("Создан дефолтный админ пользователь с ролями: {}. Пожалуйста, измените пароль после первого входа!", 
                    savedAdmin.getRoles());
            
            // Отправляем пароль в Telegram, если настроен бот
            telegramService.sendAdminCredentials("admin", defaultAdminPassword);
            
            return savedAdmin;
        });
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        AdminUser user = adminUserRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("Admin not found"));
        Set<AdminRole> roles = user.getRoles();
        if (roles == null || roles.isEmpty()) {
            roles = Set.of(AdminRole.MANAGER);
        }
        return new User(
                user.getUsername(),
                user.getPasswordHash(),
                user.isEnabled(),
                true,
                true,
                true,
                roles.stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                        .toList()
        );
    }

    public void changePassword(String username, String currentPassword, String newPassword) {
        AdminUser user = adminUserRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден"));

        // Проверяем текущий пароль
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Неверный текущий пароль");
        }

        // Проверяем, что новый пароль отличается от текущего
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Новый пароль должен отличаться от текущего");
        }

        // Обновляем пароль
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        adminUserRepository.save(user);
        log.info("Пароль успешно изменен для пользователя: {}", username);
    }

    @Transactional(readOnly = true)
    public List<AdminUserDto> getAllUsers() {
        return adminUserRepository.findAllWithOptionalOrganizer().stream()
                .sorted((left, right) -> left.getUsername().compareToIgnoreCase(right.getUsername()))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public AdminUserDto createUser(CreateAdminUserRequest request) {
        String username = request.username().trim();
        if (adminUserRepository.findByUsernameIgnoreCase(username).isPresent()) {
            throw new IllegalArgumentException("Пользователь с таким логином уже существует");
        }
        Set<AdminRole> roles = normalizeRoles(request.roles());
        Organizer organizer = organizerFor(roles, request.organizerId());
        AdminUser user = adminUserRepository.save(AdminUser.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(request.password()))
                .roles(roles)
                .enabled(true)
                .createdAt(Instant.now())
                .organizer(organizer)
                .build());
        return toDto(user);
    }

    @Transactional
    public AdminUserDto updateUser(UUID id, UpdateAdminUserRequest request, String actorUsername) {
        AdminUser user = adminUserRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден"));
        boolean self = user.getUsername().equalsIgnoreCase(actorUsername);

        if (request.roles() != null) {
            Set<AdminRole> roles = normalizeRoles(request.roles());
            if (self && user.getRoles() != null && user.getRoles().contains(AdminRole.ADMIN) && !roles.contains(AdminRole.ADMIN)) {
                throw new IllegalArgumentException("Нельзя снять с себя роль администратора");
            }
            if (isLastEnabledAdmin(user) && !roles.contains(AdminRole.ADMIN)) {
                throw new IllegalArgumentException("В системе должен остаться хотя бы один администратор");
            }
            user.setRoles(roles);
            user.setOrganizer(organizerFor(roles, request.organizerId()));
        }

        if (request.enabled() != null) {
            if (self && !request.enabled()) {
                throw new IllegalArgumentException("Нельзя отключить собственный вход");
            }
            if (isLastEnabledAdmin(user) && !request.enabled()) {
                throw new IllegalArgumentException("Нельзя отключить последнего администратора");
            }
            user.setEnabled(request.enabled());
            if (user.getOrganizer() != null && user.getRoles() != null && user.getRoles().contains(AdminRole.ORGANIZER)
                    && organizerAccountCount(user.getOrganizer().getId()) <= 1) {
                user.getOrganizer().setEnabled(request.enabled());
                organizerRepository.save(user.getOrganizer());
            }
        }

        String password = request.password() == null ? null : request.password().trim();
        if (password != null && !password.isBlank()) {
            if (password.length() < 8) {
                throw new IllegalArgumentException("Пароль должен быть от 8 до 72 символов");
            }
            user.setPasswordHash(passwordEncoder.encode(password));
        }

        return toDto(adminUserRepository.save(user));
    }

    private Set<AdminRole> normalizeRoles(Set<AdminRole> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Назначьте хотя бы одну роль");
        }
        return EnumSet.copyOf(roles);
    }

    private Organizer organizerFor(Set<AdminRole> roles, Long organizerId) {
        boolean needsOrganizer = roles.contains(AdminRole.ORGANIZER);
        boolean platform = roles.contains(AdminRole.ADMIN) || roles.contains(AdminRole.MANAGER);
        if (platform && organizerId != null) {
            throw new IllegalArgumentException("Администратора и менеджера нельзя привязать к организатору");
        }
        if (needsOrganizer && organizerId == null) {
            throw new IllegalArgumentException("Для роли организатора выберите организатора");
        }
        if (organizerId == null) {
            return null;
        }
        if (!needsOrganizer && !roles.contains(AdminRole.CHECKIN)) {
            throw new IllegalArgumentException("К организатору можно привязать организатора или сотрудника на входе");
        }
        return organizerRepository.findById(organizerId)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
    }

    private boolean isLastEnabledAdmin(AdminUser user) {
        if (user.getRoles() == null || !user.getRoles().contains(AdminRole.ADMIN) || !user.isEnabled()) {
            return false;
        }
        return adminUserRepository.findAll().stream()
                .filter(AdminUser::isEnabled)
                .filter(item -> item.getRoles() != null && item.getRoles().contains(AdminRole.ADMIN))
                .count() <= 1;
    }

    private long organizerAccountCount(Long organizerId) {
        return adminUserRepository.findByOrganizerId(organizerId).stream()
                .filter(item -> item.getRoles() != null && item.getRoles().contains(AdminRole.ORGANIZER))
                .count();
    }

    private AdminUserDto toDto(AdminUser user) {
        Organizer organizer = user.getOrganizer();
        return new AdminUserDto(
                user.getId(),
                user.getUsername(),
                user.getRoles() != null ? user.getRoles() : Set.of(),
                user.isEnabled(),
                user.getCreatedAt(),
                organizer == null ? null : organizer.getId(),
                organizer == null ? null : organizer.getName(),
                user.getTelegramChatId() != null && !user.getTelegramChatId().isBlank()
        );
    }
}

