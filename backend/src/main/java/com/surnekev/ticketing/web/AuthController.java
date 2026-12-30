package com.surnekev.ticketing.web;

import com.surnekev.ticketing.dto.AuthRequest;
import com.surnekev.ticketing.dto.AuthResponse;
import com.surnekev.ticketing.dto.LoginChallengeRequest;
import com.surnekev.ticketing.dto.LoginChallengeResponse;
import com.surnekev.ticketing.dto.LoginVerifyRequest;
import com.surnekev.ticketing.service.AdminLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(name = "spring.data.redis.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final RedisTemplate<String, String> redisTemplate;
    private final AdminLoginService adminLoginService;

    @PostMapping("/login")
    public ResponseEntity<LoginChallengeResponse> login(@RequestBody @Valid AuthRequest request,
                                                        HttpServletRequest httpRequest) {
        try {
            var authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username().trim(), request.password()));

            try {
                String clientIp = getClientIp(httpRequest);
                String key = "rate_limit:login:" + clientIp;
                redisTemplate.delete(key);
            } catch (Exception e) {
                log.warn("Redis unavailable for clearing rate limit: {}", e.getMessage());
            }

            LoginChallengeResponse challenge = adminLoginService.startChallenge(authentication.getName());
            log.info("Login challenge started for user: {}", authentication.getName());
            return ResponseEntity.ok(challenge);
        } catch (BadCredentialsException e) {
            log.warn("Failed login attempt for user: {} from IP: {}", request.username().trim(), getClientIp(httpRequest));
            throw e;
        }
    }

    @GetMapping("/login/challenge/{challengeId}")
    public ResponseEntity<LoginChallengeResponse> challengeStatus(@PathVariable String challengeId) {
        return ResponseEntity.ok(adminLoginService.challengeStatus(challengeId));
    }

    @PostMapping("/login/resend")
    public ResponseEntity<LoginChallengeResponse> resend(@RequestBody @Valid LoginChallengeRequest request) {
        return ResponseEntity.ok(adminLoginService.resendCode(request.challengeId()));
    }

    @PostMapping("/login/verify")
    public ResponseEntity<AuthResponse> verify(@RequestBody @Valid LoginVerifyRequest request,
                                               HttpServletRequest httpRequest) {
        AuthResponse response = adminLoginService.verifyCode(request.challengeId(), request.code());
        try {
            redisTemplate.delete("rate_limit:login:" + getClientIp(httpRequest));
        } catch (Exception e) {
            log.warn("Redis unavailable for clearing rate limit: {}", e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }
        return request.getRemoteAddr();
    }
}
