package com.surnekev.ticketing.config;

import com.surnekev.ticketing.security.JwtAuthenticationFilter;
import com.surnekev.ticketing.security.RateLimitFilter;
import com.surnekev.ticketing.security.NoOpRateLimitFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${spring.data.redis.enabled:true}")
    private boolean redisEnabled;

    @Value("${app.swagger-enabled:true}")
    private boolean swaggerEnabled;

    @Value("${app.cors-allowed-origins:*}")
    private String corsAllowedOrigins;

    /**
     * Схемы и афиши лежат вне контроллеров. Игнорируем цепочку фильтров,
     * иначе статический ресурс /uploads/** получает 403 до раздачи файла.
     */
    @Bean
    public WebSecurityCustomizer uploadsSecurityCustomizer() {
        return web -> web.ignoring().requestMatchers("/uploads/**");
    }

    @Bean
    public SecurityFilterChain apiSecurity(HttpSecurity http,
                                           JwtAuthenticationFilter jwtAuthenticationFilter,
                                           RateLimitFilter rateLimitFilter,
                                           NoOpRateLimitFilter noOpRateLimitFilter) throws Exception {
        var rateLimitFilterToUse = redisEnabled ? rateLimitFilter : noOpRateLimitFilter;

        http.csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(registry -> {
                        registry
                        // Разрешаем OPTIONS для CORS preflight
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        // Публичные эндпоинты
                        .requestMatchers(HttpMethod.GET, "/api/concerts/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/reservations").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/reservations/*/payment").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/reservations/*/payment/tips-qr").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/reservations/*/payment").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/reservations/*/payment/receipt").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/promo-codes/preview").permitAll()
                        .requestMatchers("/api/concerts/*/selection-holds").permitAll()
                        .requestMatchers("/api/checkin", "/api/checkin/**").hasAnyRole("ADMIN", "MANAGER", "CHECKIN", "ORGANIZER")
                        .requestMatchers(HttpMethod.POST, "/api/partner-request").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login/verify", "/api/auth/login/resend").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/login/challenge/*").permitAll()
                        .requestMatchers("/api/telegram/webhook").permitAll()
                        .requestMatchers("/ws-seat-status", "/ws-seat-status/**").permitAll()
                        // Публичный доступ к загруженным файлам (схемы, афиши)
                        .requestMatchers("/uploads/**").permitAll();
                        if (swaggerEnabled) {
                            registry.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                        }
                        registry
                        // Все админские эндпоинты требуют аутентификации
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "MANAGER", "CHECKIN", "ORGANIZER")
                        .anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                    // Запрос без действующего токена, в том числе с истёкшим,
                    // получает 401, чтобы интерфейс вернул пользователя ко входу.
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"Сессия истекла или требуется вход. Войдите снова\"}");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"Недостаточно прав для этого действия\"}");
                }))
                .addFilterBefore(rateLimitFilterToUse, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (origins.size() == 1 && "*".equals(origins.get(0))) {
            configuration.setAllowedOriginPatterns(List.of("*"));
        } else {
            configuration.setAllowedOrigins(origins);
        }
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder();
        return new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return bcrypt.encode(rawPassword);
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                if (encodedPassword != null && encodedPassword.startsWith("$2")) {
                    return bcrypt.matches(rawPassword, encodedPassword);
                }
                return encodedPassword != null && encodedPassword.contentEquals(rawPassword);
            }
        };
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }
}

