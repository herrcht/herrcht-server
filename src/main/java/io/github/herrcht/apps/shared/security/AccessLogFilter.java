package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.logging.LogContextHelper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.LOWEST_PRECEDENCE - 20)
public class AccessLogFilter extends OncePerRequestFilter {

    private static final Logger ACCESS_LOG = LoggerFactory.getLogger("io.github.herrcht.apps.shared.logging.AccessLog");

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            String clientIp = LogContextHelper.sanitizeToken(request.getRemoteAddr());
            String sessionRef = LogContextHelper.resolveSessionRef(request);
            String userRef = resolveUserRef(request);
            String path = LogContextHelper.sanitizeForLog(request.getRequestURI()); // sem query params
            int status = response.getStatus();

            MDC.put(LogContextHelper.MDC_CLIENT_IP, clientIp);
            MDC.put(LogContextHelper.MDC_SESSION_REF, sessionRef);
            MDC.put("user_ref", userRef);
            try {
                ACCESS_LOG.info("Access log [HTTP]: method={}, path={}, status={}, duration_ms={}, ip={}, session_id={}, user_id={}",
                        request.getMethod(), path, status, durationMs, clientIp, sessionRef, userRef);
            } finally {
                MDC.remove("user_ref");
            }
        }
    }

    private String resolveUserRef(HttpServletRequest request) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return "none";
        }
        return LogContextHelper.tokenizeUserId(auth.getName());
    }
}
