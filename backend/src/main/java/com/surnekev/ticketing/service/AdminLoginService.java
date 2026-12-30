package com.surnekev.ticketing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.dto.AuthResponse;
import com.surnekev.ticketing.dto.LoginChallengeResponse;
import com.surnekev.ticketing.repository.AdminUserRepository;
import com.surnekev.ticketing.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminLoginService {

    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(10);
    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final String CHALLENGE_PREFIX = "auth:challenge:";
    private static final String LINK_PREFIX = "auth:link:";

    private final StringRedisTemplate redisTemplate;
    private final AdminUserRepository adminUserRepository;
    private final TelegramService telegramService;
    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    public LoginChallengeResponse startChallenge(String username) {
        AdminUser user = adminUserRepository.findWithOrganizerByUsername(username == null ? "" : username.trim())
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        String challengeId = UUID.randomUUID().toString();
        Challenge challenge = new Challenge();
        challenge.username = user.getUsername();
        challenge.attempts = 0;
        challenge.codeSent = false;

        boolean linked = StringUtils.hasText(user.getTelegramChatId());
        if (linked) {
            sendCode(challenge, user.getTelegramChatId());
        } else {
            challenge.linkToken = UUID.randomUUID().toString().replace("-", "");
            redisTemplate.opsForValue().set(LINK_PREFIX + challenge.linkToken, challengeId, CHALLENGE_TTL);
        }
        saveChallenge(challengeId, challenge);
        return toResponse(challengeId, challenge, user);
    }

    public LoginChallengeResponse challengeStatus(String challengeId) {
        Challenge challenge = readChallenge(challengeId);
        AdminUser user = requireUser(challenge.username);
        return toResponse(challengeId, challenge, user);
    }

    public LoginChallengeResponse resendCode(String challengeId) {
        Challenge challenge = readChallenge(challengeId);
        AdminUser user = requireUser(challenge.username);
        if (!StringUtils.hasText(user.getTelegramChatId())) {
            throw new IllegalArgumentException("Сначала привяжите Telegram");
        }
        sendCode(challenge, user.getTelegramChatId());
        saveChallenge(challengeId, challenge);
        return toResponse(challengeId, challenge, user);
    }

    public AuthResponse verifyCode(String challengeId, String code) {
        Challenge challenge = readChallenge(challengeId);
        if (!challenge.codeSent || !StringUtils.hasText(challenge.codeHash)) {
            throw new IllegalArgumentException("Сначала получите код в Telegram");
        }
        if (challenge.attempts >= MAX_CODE_ATTEMPTS) {
            redisTemplate.delete(CHALLENGE_PREFIX + challengeId);
            throw new IllegalArgumentException("Слишком много неверных попыток. Войдите снова");
        }
        if (challenge.codeExpiresAt > 0 && challenge.codeExpiresAt < System.currentTimeMillis()) {
            throw new IllegalArgumentException("Код истек. Запросите новый код");
        }
        if (!hash(challenge.username + ":" + code).equals(challenge.codeHash)) {
            challenge.attempts += 1;
            saveChallenge(challengeId, challenge);
            throw new IllegalArgumentException("Неверный код");
        }
        AdminUser user = requireUser(challenge.username);
        redisTemplate.delete(CHALLENGE_PREFIX + challengeId);
        if (StringUtils.hasText(challenge.linkToken)) {
            redisTemplate.delete(LINK_PREFIX + challenge.linkToken);
        }
        return issueToken(user);
    }

    @Transactional
    public void bindTelegramByStartPayload(String startPayload, String chatId) {
        if (!StringUtils.hasText(startPayload) || !startPayload.startsWith("link_") || !StringUtils.hasText(chatId)) {
            return;
        }
        String linkToken = startPayload.substring("link_".length());
        String challengeId = redisTemplate.opsForValue().get(LINK_PREFIX + linkToken);
        if (!StringUtils.hasText(challengeId)) {
            telegramService.sendMessageToChat(chatId, "Ссылка для входа устарела. Вернитесь на страницу входа и начните снова.");
            return;
        }
        Challenge challenge = readChallenge(challengeId);
        AdminUser user = requireUser(challenge.username);
        adminUserRepository.findByTelegramChatId(chatId).ifPresent(existing -> {
            if (!existing.getId().equals(user.getId())) {
                throw new IllegalArgumentException("Этот Telegram уже привязан к другому пользователю");
            }
        });
        user.setTelegramChatId(chatId);
        adminUserRepository.save(user);
        sendCode(challenge, chatId);
        saveChallenge(challengeId, challenge);
        telegramService.sendMessageToChat(chatId, "Telegram привязан. Код входа отправлен отдельным сообщением.");
        log.info("Telegram linked for admin user {}", user.getUsername());
    }

    private void sendCode(Challenge challenge, String chatId) {
        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        challenge.codeHash = hash(challenge.username + ":" + code);
        challenge.codeSent = true;
        challenge.codeExpiresAt = System.currentTimeMillis() + CODE_TTL.toMillis();
        challenge.attempts = 0;
        if (!telegramService.sendLoginCode(chatId, code)) {
            challenge.codeSent = false;
            challenge.codeHash = null;
            throw new IllegalStateException("Не удалось отправить код в Telegram. Проверьте, что бот доступен, и попробуйте снова");
        }
    }

    private AuthResponse issueToken(AdminUser user) {
        List<String> roles = user.getRoles() == null
                ? List.of()
                : user.getRoles().stream().map(role -> "ROLE_" + role.name()).toList();
        Long organizerId = user.getOrganizer() != null ? user.getOrganizer().getId() : null;
        String organizerName = user.getOrganizer() != null ? user.getOrganizer().getName() : null;
        Map<String, Object> claims = new HashMap<>();
        claims.put("roles", roles);
        if (organizerId != null) {
            claims.put("organizerId", organizerId);
            claims.put("organizerName", organizerName);
        }
        String token = jwtService.generateToken(user.getUsername(), claims);
        return new AuthResponse(token, jwtService.getTtlSeconds(), roles, organizerId, organizerName);
    }

    private LoginChallengeResponse toResponse(String challengeId, Challenge challenge, AdminUser user) {
        boolean linked = StringUtils.hasText(user.getTelegramChatId());
        String status = linked ? "CODE_REQUIRED" : "TELEGRAM_LINK_REQUIRED";
        String telegramLink = null;
        if (!linked && StringUtils.hasText(challenge.linkToken)) {
            telegramLink = telegramService.telegramLink("link_" + challenge.linkToken);
        }
        long expiresIn = Math.max(1, redisTemplate.getExpire(CHALLENGE_PREFIX + challengeId));
        return new LoginChallengeResponse(status, challengeId, expiresIn, linked, challenge.codeSent, telegramLink);
    }

    private Challenge readChallenge(String challengeId) {
        String raw = redisTemplate.opsForValue().get(CHALLENGE_PREFIX + challengeId);
        if (!StringUtils.hasText(raw)) {
            throw new IllegalArgumentException("Время входа истекло. Введите логин и пароль снова");
        }
        try {
            return objectMapper.readValue(raw, Challenge.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Время входа истекло. Введите логин и пароль снова");
        }
    }

    private void saveChallenge(String challengeId, Challenge challenge) {
        try {
            redisTemplate.opsForValue().set(
                    CHALLENGE_PREFIX + challengeId,
                    objectMapper.writeValueAsString(challenge),
                    CHALLENGE_TTL
            );
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Не удалось сохранить вход");
        }
    }

    private AdminUser requireUser(String username) {
        return adminUserRepository.findWithOrganizerByUsername(username)
                .orElseThrow(() -> new BadCredentialsException("User not found"));
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Не удалось проверить код");
        }
    }

    public static class Challenge {
        public String username;
        public String codeHash;
        public String linkToken;
        public int attempts;
        public boolean codeSent;
        public long codeExpiresAt;
    }
}
