package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.security.ratelimit.RateLimitStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;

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

        String clientIp = request.getRemoteAddr();
        String safePath = sanitizeForLog(request.getRequestURI());
        if (rateLimitConfig.isWarnOnPrivateIp() && isPrivateOrInternalIp(clientIp)) {
            log.warn("Notice [PRIVATE_CLIENT_IP]: Request received with private/internal remoteAddr=[{}] on path=[{}]. Verify reverse proxy X-Forwarded-For headers and HERRCHT_INTERNAL_PROXIES.",
                    clientIp, safePath);
        }

        int limit = rateLimitConfig.getRequestsPerMinute();
        long currentMinute = Instant.now().getEpochSecond() / 60;

        int currentCount = rateLimitStore.incrementAndGet(clientIp, currentMinute);
        int remaining = Math.max(0, limit - currentCount);

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (currentCount > limit) {
            if (currentCount == limit + 1 || currentCount % 100 == 0) {
                log.warn("Security audit [RATE_LIMIT_EXCEEDED]: method={}, path={}, ip={}, count={}, limit={}",
                        request.getMethod(), safePath, clientIp, currentCount, limit);
            }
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
                    escapeJson(safePath),
                    ErrorCode.RATE_LIMIT_EXCEEDED.name()
            ));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPrivateOrInternalIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
                return true;
            }
            byte[] bytes = address.getAddress();
            return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
        } catch (UnknownHostException ignored) {
            return false;
        }
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }

    private static String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}