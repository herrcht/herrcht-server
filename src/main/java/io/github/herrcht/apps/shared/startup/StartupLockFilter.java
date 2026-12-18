package io.github.herrcht.apps.shared.startup;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class StartupLockFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_DURING_STARTUP = Set.of(
            "/api/version",
            "/api/status",
            "/api/ping"
    );

    private final ServerReadinessService readinessService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (readinessService.isReady()) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        if (!path.startsWith("/api/") || ALLOWED_DURING_STARTUP.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String safePath = sanitizeForLog(path);
        log.debug("Request rejected while server is starting: method={}, path={}, remoteAddr={}",
                request.getMethod(), safePath, request.getRemoteAddr());

        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setHeader("Retry-After", "5");
        response.getWriter().write("""
                {
                  "type": "/errors/server-starting",
                  "title": "Service Unavailable",
                  "status": 503,
                  "code": "SERVER_STARTING",
                  "instance": "%s",
                  "detail": "Server is currently initializing world state. Please retry shortly."
                }
                """.formatted(escapeJson(safePath)));
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }

    private static String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}