package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.logging.LogContextHelper;
import io.github.herrcht.apps.shared.security.ratelimit.RateLimitStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final ServerProperties serverProperties;
    private final RateLimitStore rateLimitStore;

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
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

        String clientIp = LogContextHelper.sanitizeToken(request.getRemoteAddr());
        String safePath = LogContextHelper.sanitizeForLog(request.getRequestURI());
        String sessionRef = LogContextHelper.resolveSessionRef(request);

        request.setAttribute(LogContextHelper.ATTR_SESSION_REF_INPUT, sessionRef);
        MDC.put(LogContextHelper.MDC_CLIENT_IP, clientIp);
        MDC.put(LogContextHelper.MDC_SESSION_REF, sessionRef);

        try {
            if (rateLimitConfig.isWarnOnPrivateIp() && isPrivateOrInternalIp(clientIp)) {
                log.warn("Security warning [PRIVATE_CLIENT_IP]: remoteAddr={}, session={}, path={}",
                        clientIp, sessionRef, safePath);
            }

            int limit = rateLimitConfig.getRequestsPerMinute();
            long currentMinute = Instant.now().getEpochSecond() / 60;

            int currentCount = rateLimitStore.incrementAndGet(clientIp, currentMinute);
            int remaining = Math.max(0, limit - currentCount);

            response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

            if (currentCount > limit) {
                if (currentCount == limit + 1 || currentCount % 100 == 0) {
                    log.warn("Security audit [RATE_LIMIT_EXCEEDED]: method={}, path={}, ip={}, session={}, count={}, limit={}",
                            request.getMethod(), safePath, clientIp, sessionRef, currentCount, limit);
                }
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.setContentType("application/problem+json;charset=UTF-8");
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
        } finally {
            MDC.remove(LogContextHelper.MDC_CLIENT_IP);
            MDC.remove(LogContextHelper.MDC_SESSION_REF);
        }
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

    private static String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}