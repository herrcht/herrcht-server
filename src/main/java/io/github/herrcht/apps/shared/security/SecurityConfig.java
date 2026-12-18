package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.config.CorsProperties;
import io.github.herrcht.apps.shared.logging.LogContextHelper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@Slf4j
public class SecurityConfig {

    private final RateLimitFilter rateLimitFilter;
    private final ObjectProvider<AdminShellFilter> adminShellFilterProvider;

    public SecurityConfig(
            RateLimitFilter rateLimitFilter,
            ObjectProvider<AdminShellFilter> adminShellFilterProvider
    ) {
        this.rateLimitFilter = rateLimitFilter;
        this.adminShellFilterProvider = adminShellFilterProvider;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                )
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);

        AdminShellFilter adminShellFilter = adminShellFilterProvider.getIfAvailable();
        if (adminShellFilter != null) {
            http.addFilterBefore(adminShellFilter, RateLimitFilter.class);
        }

        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/email/revert").permitAll()
                        .requestMatchers("/api/auth/password/forgot", "/api/auth/password/reset").permitAll()
                        .requestMatchers("/api/status", "/api/ping", "/api/version").permitAll()
                        .requestMatchers("/api/economy/coefficients").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers("/ws/chat").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            String safeTarget = formatTarget(request.getRequestURI(), request.getQueryString());
                            String sessionRef = LogContextHelper.resolveSessionRef(request);
                            MDC.put(LogContextHelper.MDC_CLIENT_IP, LogContextHelper.sanitizeToken(request.getRemoteAddr()));
                            MDC.put(LogContextHelper.MDC_SESSION_REF, sessionRef);
                            try {
                                log.warn("Security audit [AUTHENTICATION_REQUIRED]: method={}, target={}, session={}, remoteAddr={}",
                                        request.getMethod(), safeTarget, sessionRef, request.getRemoteAddr());
                            } finally {
                                MDC.remove(LogContextHelper.MDC_CLIENT_IP);
                                MDC.remove(LogContextHelper.MDC_SESSION_REF);
                            }
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("""
                                    {
                                      "type": "/errors/unauthenticated",
                                      "title": "Unauthorized",
                                      "status": 401,
                                      "detail": "Authentication is required to access this resource.",
                                      "instance": "%s",
                                      "code": "UNAUTHENTICATED"
                                    }
                                    """.formatted(escapeJson(LogContextHelper.sanitizeForLog(request.getRequestURI()))));
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            String actorId = resolveActorIdentifier(SecurityContextHolder.getContext().getAuthentication());
                            String safeTarget = formatTarget(request.getRequestURI(), request.getQueryString());
                            String sessionRef = LogContextHelper.resolveSessionRef(request);
                            MDC.put(LogContextHelper.MDC_CLIENT_IP, LogContextHelper.sanitizeToken(request.getRemoteAddr()));
                            MDC.put(LogContextHelper.MDC_SESSION_REF, sessionRef);
                            try {
                                log.warn("Security audit [ACCESS_DENIED]: actor={}, method={}, target={}, session={}, remoteAddr={}",
                                        actorId, request.getMethod(), safeTarget, sessionRef, request.getRemoteAddr());
                            } finally {
                                MDC.remove(LogContextHelper.MDC_CLIENT_IP);
                                MDC.remove(LogContextHelper.MDC_SESSION_REF);
                            }
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("""
                                    {
                                      "type": "/errors/access-denied",
                                      "title": "Forbidden",
                                      "status": 403,
                                      "detail": "You do not have permission to perform this action.",
                                      "instance": "%s",
                                      "code": "ACCESS_DENIED"
                                    }
                                    """.formatted(escapeJson(LogContextHelper.sanitizeForLog(request.getRequestURI()))));
                        })
                );

        return http.build();
    }

    private static String formatTarget(String uri, String query) {
        String cleanUri = LogContextHelper.sanitizeForLog(uri);
        if (query == null || query.isBlank()) {
            return cleanUri;
        }
        return cleanUri + "?" + LogContextHelper.sanitizeForLog(query);
    }

    private static String resolveActorIdentifier(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return "anonymous";
        }
        if (authentication.getPrincipal() instanceof AuthenticatedActor actor && actor.getId() != null) {
            return actor.getId().toString();
        }
        return LogContextHelper.sanitizeForLog(authentication.getName());
    }

    private static String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        CorsConfiguration config = new CorsConfiguration();
        if (corsProperties.getAllowedOrigins().contains("*")) {
            throw new IllegalStateException(
                    "Security violation: wildcard '*' is not allowed in herrcht.cors.allowed-origins."
            );
        }
        config.setAllowedOrigins(corsProperties.getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Auth-Token"));
        config.setExposedHeaders(List.of("X-Auth-Token"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        source.registerCorsConfiguration("/ws/**", config);
        source.registerCorsConfiguration("/actuator/health", config);
        return source;
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}