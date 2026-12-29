package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.AdminRole;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.dto.CreateOrganizerRequest;
import com.surnekev.ticketing.dto.CreateOrganizerStaffRequest;
import com.surnekev.ticketing.dto.OrganizerEventDto;
import com.surnekev.ticketing.dto.OrganizerStaffDto;
import com.surnekev.ticketing.dto.OrganizerSummaryDto;
import com.surnekev.ticketing.dto.PayoutCardDto;
import com.surnekev.ticketing.dto.UpdateOrganizerRequest;
import com.surnekev.ticketing.dto.UpdatePaymentAccessRequest;
import com.surnekev.ticketing.dto.UpdatePayoutCardRequest;
import com.surnekev.ticketing.repository.AdminUserRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.OrganizerRepository;
import com.surnekev.ticketing.repository.TicketRepository;
import com.surnekev.ticketing.util.CardNumbers;
import com.surnekev.ticketing.util.TipsLinks;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OrganizerService {

    private final OrganizerRepository organizerRepository;
    private final AdminUserRepository adminUserRepository;
    private final ConcertRepository concertRepository;
    private final TicketRepository ticketRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public OrganizerSummaryDto register(CreateOrganizerRequest request) {
        if (adminUserRepository.findByUsernameIgnoreCase(request.username().trim()).isPresent()) {
            throw new IllegalArgumentException("Пользователь с таким логином уже существует");
        }
        String email = blankToNull(request.email());
        if (email != null && !email.contains("@")) {
            throw new IllegalArgumentException("Некорректный email");
        }

        Organizer organizer = organizerRepository.save(Organizer.builder()
                .name(request.name().trim())
                .contactName(blankToNull(request.contactName()))
                .phone(blankToNull(request.phone()))
                .email(email)
                .enabled(true)
                .createdAt(Instant.now())
                .build());

        adminUserRepository.save(AdminUser.builder()
                .username(request.username().trim())
                .passwordHash(passwordEncoder.encode(request.password()))
                .roles(Set.of(AdminRole.ORGANIZER))
                .enabled(true)
                .createdAt(Instant.now())
                .organizer(organizer)
                .build());

        return get(organizer.getId());
    }

    @Transactional
    public OrganizerSummaryDto addStaff(Long organizerId, CreateOrganizerStaffRequest request) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
        String username = request.username().trim();
        if (adminUserRepository.findByUsernameIgnoreCase(username).isPresent()) {
            throw new IllegalArgumentException("Пользователь с таким логином уже существует");
        }
        AdminRole role;
        try {
            role = AdminRole.valueOf(request.role().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Укажите роль сотрудника");
        }
        if (role != AdminRole.ORGANIZER && role != AdminRole.CHECKIN) {
            throw new IllegalArgumentException("Сотруднику организатора можно назначить роль организатора или проверки билетов");
        }
        adminUserRepository.save(AdminUser.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(request.password()))
                .roles(Set.of(role))
                .enabled(true)
                .createdAt(Instant.now())
                .organizer(organizer)
                .build());
        return get(organizer.getId());
    }

    @Transactional
    public OrganizerSummaryDto update(Long id, UpdateOrganizerRequest request) {
        Organizer organizer = organizerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));

        String email = blankToNull(request.email());
        if (email != null && !email.contains("@")) {
            throw new IllegalArgumentException("Некорректный email");
        }
        String password = blankToNull(request.password());
        if (password != null && (password.length() < 8 || password.length() > 72)) {
            throw new IllegalArgumentException("Пароль должен быть от 8 до 72 символов");
        }

        String username = request.username().trim();
        AdminUser current = organizerAccount(organizer);
        adminUserRepository.findByUsernameIgnoreCase(username).ifPresent(existing -> {
            if (current == null || !existing.getId().equals(current.getId())) {
                throw new IllegalArgumentException("Пользователь с таким логином уже существует");
            }
        });
        AdminUser account = current;
        if (account == null) {
            if (password == null) {
                throw new IllegalArgumentException("У организатора нет входа. Укажите пароль, чтобы создать логин");
            }
            account = AdminUser.builder()
                    .username(username)
                    .passwordHash(passwordEncoder.encode(password))
                    .roles(Set.of(AdminRole.ORGANIZER))
                    .enabled(request.enabled() == null || request.enabled())
                    .createdAt(Instant.now())
                    .organizer(organizer)
                    .build();
        } else {
            account.setUsername(username);
            if (password != null) {
                account.setPasswordHash(passwordEncoder.encode(password));
            }
            if (request.enabled() != null) {
                account.setEnabled(request.enabled());
            }
            if (account.getRoles() == null || !account.getRoles().contains(AdminRole.ORGANIZER)) {
                account.setRoles(Set.of(AdminRole.ORGANIZER));
            }
        }
        adminUserRepository.save(account);

        organizer.setName(request.name().trim());
        organizer.setContactName(blankToNull(request.contactName()));
        organizer.setPhone(blankToNull(request.phone()));
        organizer.setEmail(email);
        if (request.enabled() != null) {
            organizer.setEnabled(request.enabled());
        }
        if (request.payoutCardNumber() != null || request.payoutCardHolder() != null || request.payoutCardBank() != null) {
            applyPayoutCard(organizer, request.payoutCardHolder(), request.payoutCardBank(), request.payoutCardNumber());
        }
        if (request.tipsLink() != null) {
            organizer.setTipsLink(TipsLinks.normalize(request.tipsLink()));
        }
        organizerRepository.save(organizer);
        return get(organizer.getId());
    }

    @Transactional
    public OrganizerSummaryDto updatePaymentAccess(Long id, UpdatePaymentAccessRequest request) {
        Organizer organizer = organizerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
        if (request.payoutCardEnabled() != null) {
            organizer.setPayoutCardEnabled(request.payoutCardEnabled());
        }
        if (request.tipsLinkEnabled() != null) {
            organizer.setTipsLinkEnabled(request.tipsLinkEnabled());
        }
        organizerRepository.save(organizer);
        return get(organizer.getId());
    }

    @Transactional(readOnly = true)
    public PayoutCardDto currentPayoutCard(Long organizerId) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
        return toPayoutCard(organizer);
    }

    @Transactional
    public PayoutCardDto updatePayoutCard(Long organizerId, UpdatePayoutCardRequest request) {
        Organizer organizer = organizerRepository.findById(organizerId)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
        if (!organizer.isPayoutCardEnabled() && !organizer.isTipsLinkEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Способы оплаты пока не подключены администратором");
        }
        boolean cardSent = request.holder() != null || request.bank() != null || request.number() != null;
        if (cardSent) {
            if (!organizer.isPayoutCardEnabled()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Оплата по номеру карты не подключена администратором");
            }
            applyPayoutCard(organizer, request.holder(), request.bank(), request.number());
        }
        if (request.tipsLink() != null) {
            if (!organizer.isTipsLinkEnabled()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Оплата через tips.tips не подключена администратором");
            }
            organizer.setTipsLink(TipsLinks.normalize(request.tipsLink()));
        }
        organizerRepository.save(organizer);
        return toPayoutCard(organizer);
    }

    public static void applyPayoutCard(Organizer organizer, String holder, String bank, String number) {
        String digits = CardNumbers.digits(number);
        String cardHolder = blankToNullStatic(holder);
        String cardBank = blankToNullStatic(bank);
        if (digits == null && cardHolder == null && cardBank == null) {
            organizer.setPayoutCardHolder(null);
            organizer.setPayoutCardBank(null);
            organizer.setPayoutCardNumber(null);
            return;
        }
        if (cardHolder == null) {
            throw new IllegalArgumentException("Укажите ФИО получателя, как в банке");
        }
        if (!CardNumbers.valid(digits)) {
            throw new IllegalArgumentException("Проверьте номер карты");
        }
        organizer.setPayoutCardHolder(cardHolder);
        organizer.setPayoutCardBank(cardBank);
        organizer.setPayoutCardNumber(digits);
    }

    public static PayoutCardDto toPayoutCard(Organizer organizer) {
        boolean cardEnabled = organizer.isPayoutCardEnabled();
        String digits = cardEnabled ? organizer.getPayoutCardNumber() : null;
        String holder = cardEnabled ? organizer.getPayoutCardHolder() : null;
        boolean configured = digits != null && holder != null;
        return new PayoutCardDto(
                holder,
                cardEnabled ? organizer.getPayoutCardBank() : null,
                CardNumbers.format(digits),
                CardNumbers.mask(digits),
                configured,
                cardEnabled,
                organizer.isTipsLinkEnabled(),
                organizer.isTipsLinkEnabled() ? organizer.getTipsLink() : null
        );
    }

    private AdminUser organizerAccount(Organizer organizer) {
        return adminUserRepository.findByOrganizerId(organizer.getId()).stream()
                .filter(user -> user.getRoles() != null && user.getRoles().contains(AdminRole.ORGANIZER))
                .findFirst()
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<OrganizerSummaryDto> list() {
        Map<Long, long[]> sales = salesByOrganizer();
        Map<Long, String> usernames = usernamesByOrganizer();
        return organizerRepository.findAll().stream()
                .sorted(Comparator.comparing(Organizer::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(organizer -> {
                    long[] row = sales.getOrDefault(organizer.getId(), new long[]{0, 0});
                    long events = concertRepository.findByOrganizerIdOrderByConcertDateDesc(organizer.getId()).size();
                    return toSummary(organizer, usernames.get(organizer.getId()), List.of(),
                            Map.of(organizer.getId(), new long[]{events, row[0], row[1]}),
                            staffOf(organizer.getId()));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizerSummaryDto get(Long id) {
        Organizer organizer = organizerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Организатор не найден"));
        Map<Long, long[]> byConcert = new HashMap<>();
        for (Object[] row : ticketRepository.salesByConcertForOrganizer(id)) {
            byConcert.put(((Number) row[0]).longValue(), new long[]{
                    ((Number) row[1]).longValue(),
                    ((Number) row[2]).longValue()
            });
        }
        List<OrganizerEventDto> events = concertRepository.findByOrganizerIdOrderByConcertDateDesc(id).stream()
                .map(concert -> {
                    long[] row = byConcert.getOrDefault(concert.getId(), new long[]{0, 0});
                    return new OrganizerEventDto(
                            concert.getId(),
                            concert.getTitle(),
                            concert.getSlug(),
                            concert.getConcertDate(),
                            concert.getVenue(),
                            row[0],
                            row[1]
                    );
                })
                .toList();
        long tickets = events.stream().mapToLong(OrganizerEventDto::ticketsSold).sum();
        long revenue = events.stream().mapToLong(OrganizerEventDto::revenueCents).sum();
        String username = usernamesByOrganizer().get(id);
        return new OrganizerSummaryDto(
                organizer.getId(),
                organizer.getName(),
                username,
                organizer.getContactName(),
                organizer.getPhone(),
                organizer.getEmail(),
                organizer.isEnabled(),
                organizer.getCreatedAt(),
                events.size(),
                tickets,
                revenue,
                events,
                staffOf(organizer.getId()),
                organizer.getPayoutCardHolder(),
                organizer.getPayoutCardBank(),
                CardNumbers.format(organizer.getPayoutCardNumber()),
                CardNumbers.mask(organizer.getPayoutCardNumber()),
                organizer.isPayoutCardEnabled(),
                organizer.isTipsLinkEnabled(),
                organizer.getTipsLink()
        );
    }

    private List<OrganizerStaffDto> staffOf(Long organizerId) {
        return adminUserRepository.findByOrganizerId(organizerId).stream()
                .sorted(Comparator.comparing(AdminUser::getUsername, String.CASE_INSENSITIVE_ORDER))
                .map(user -> new OrganizerStaffDto(
                        user.getId(),
                        user.getUsername(),
                        user.getRoles() == null ? Set.of() : user.getRoles(),
                        user.isEnabled(),
                        user.getCreatedAt()
                ))
                .toList();
    }

    private Map<Long, long[]> salesByOrganizer() {
        Map<Long, long[]> sales = new HashMap<>();
        for (Object[] row : ticketRepository.salesByOrganizer()) {
            sales.put(((Number) row[0]).longValue(), new long[]{
                    ((Number) row[1]).longValue(),
                    ((Number) row[2]).longValue()
            });
        }
        return sales;
    }

    private Map<Long, String> usernamesByOrganizer() {
        Map<Long, String> usernames = new HashMap<>();
        for (AdminUser user : adminUserRepository.findAllWithOrganizer()) {
            if (user.getRoles() != null && user.getRoles().contains(AdminRole.ORGANIZER)) {
                usernames.putIfAbsent(user.getOrganizer().getId(), user.getUsername());
            }
        }
        return usernames;
    }

    private OrganizerSummaryDto toSummary(Organizer organizer, String username, List<OrganizerEventDto> events,
                                          Map<Long, long[]> packed, List<OrganizerStaffDto> staff) {
        long[] row = packed.get(organizer.getId());
        long eventsCount = row == null ? events.size() : row[0];
        long tickets = row == null ? 0 : row[1];
        long revenue = row == null ? 0 : row[2];
        if (row == null && !events.isEmpty()) {
            tickets = events.stream().mapToLong(OrganizerEventDto::ticketsSold).sum();
            revenue = events.stream().mapToLong(OrganizerEventDto::revenueCents).sum();
        }
        return new OrganizerSummaryDto(
                organizer.getId(),
                organizer.getName(),
                username,
                organizer.getContactName(),
                organizer.getPhone(),
                organizer.getEmail(),
                organizer.isEnabled(),
                organizer.getCreatedAt(),
                eventsCount,
                tickets,
                revenue,
                events,
                staff,
                organizer.getPayoutCardHolder(),
                organizer.getPayoutCardBank(),
                CardNumbers.format(organizer.getPayoutCardNumber()),
                CardNumbers.mask(organizer.getPayoutCardNumber()),
                organizer.isPayoutCardEnabled(),
                organizer.isTipsLinkEnabled(),
                organizer.getTipsLink()
        );
    }

    private String blankToNull(String value) {
        return blankToNullStatic(value);
    }

    private static String blankToNullStatic(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
