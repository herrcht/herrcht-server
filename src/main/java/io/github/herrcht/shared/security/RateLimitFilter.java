package io.github.herrcht.shared.security;

import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.ErrorCode;
import io.github.herrcht.shared.security.ratelimit.RateLimitStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final ServerProperties serverProperties;
    private final RateLimitStore rateLimitStore;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        var rateLimitConfig = serverProperties.getRateLimit();
        if (!rateLimitConfig.isEnabled() || rateLimitConfig.getRequestsPerMinute() <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<String> clientIpOpt = resolveClientIp(request, rateLimitConfig.getTrustedProxies());
        if (clientIpOpt.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = clientIpOpt.get();
        int limit = rateLimitConfig.getRequestsPerMinute();
        long currentMinute = Instant.now().getEpochSecond() / 60;

        int currentCount = rateLimitStore.incrementAndGet(clientIp, currentMinute);
        int remaining = Math.max(0, limit - currentCount);

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (currentCount > limit) {
            log.warn("Security audit [RATE_LIMIT_EXCEEDED]: method={}, path={}, ip={}, limit={}",
                    request.getMethod(), request.getRequestURI(), clientIp, limit);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/problem+json");
            response.getWriter().write("""
                    {
                      "type": "/errors/%s",
                      "title": "Too Many Requests",
                      "status": 429,
                      "detail": "%s",
                      "instance": "%s",
                      "code": "%s"
                    }
                    """.formatted(
                    ErrorCode.RATE_LIMIT_EXCEEDED.slug(),
                    ErrorCode.RATE_LIMIT_EXCEEDED.getDefaultDetail(),
                    request.getRequestURI(),
                    ErrorCode.RATE_LIMIT_EXCEEDED.name()
            ));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Optional<String> resolveClientIp(HttpServletRequest request, List<String> trustedProxies) {
        String remoteAddr = request.getRemoteAddr();

        if (!isTrustedProxy(remoteAddr, trustedProxies)) {
            return Optional.of(remoteAddr);
        }

        String forwardedHeader = request.getHeader("X-Forwarded-For");
        if (forwardedHeader == null || forwardedHeader.isBlank()) {
            log.warn("Misconfiguration detected: request from trusted proxy IP [{}] has no X-Forwarded-For header. Skipping rate limit.", remoteAddr);
            return Optional.empty();
        }

        String[] hops = forwardedHeader.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String candidateIp = hops[i].trim();
            if (!candidateIp.isBlank() && !isTrustedProxy(candidateIp, trustedProxies)) {
                return Optional.of(candidateIp);
            }
        }

        log.warn("Misconfiguration detected: request from trusted proxy IP [{}] has X-Forwarded-For [{}] resolving exclusively to trusted proxy IPs (check Docker network/IPv6 proxy forwarding). Skipping rate limit.",
                remoteAddr, forwardedHeader);
        return Optional.empty();
    }

    private boolean isTrustedProxy(String ip, List<String> trustedProxies) {
        if (ip == null || ip.isBlank() || trustedProxies == null || trustedProxies.isEmpty()) {
            return false;
        }
        for (String cidr : trustedProxies) {
            try {
                if (new IpAddressMatcher(cidr.trim()).matches(ip)) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
                log.warn("Invalid CIDR configured in trusted-proxies: {}", cidr);
            }
        }
        return false;
    }
}