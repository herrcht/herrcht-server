package io.github.herrcht.apps.iam.shell;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.security.AdminShellFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminApiKeyFilter extends OncePerRequestFilter implements AdminShellFilter {
    public static final String ADMIN_KEY_HEADER = "X-Admin-Key";
    public static final String ADMIN_PATH_PREFIX = "/internal/admin";

    private final ServerProperties serverProperties;
    private final AdminTokenManager tokenManager;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        ServerProperties.AdminShell shell = serverProperties.getAdminShell();
        String uri = request.getRequestURI();
        String safeUri = sanitizeForLog(uri);
        boolean isAdminPort = shell.isEnabled() && shell.getPort() > 0 && request.getLocalPort() == shell.getPort();
        boolean isAdminPath = uri != null && uri.startsWith(ADMIN_PATH_PREFIX);

        // 1. Bloqueia acesso a /internal/admin pela porta pública (8080)
        if (!isAdminPort && isAdminPath) {
            log.warn("Shell audit [ADMIN_PUBLIC_PORT_PROBE]: method={}, path={}, remoteAddr={}",
                    request.getMethod(), safeUri, request.getRemoteAddr());
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        // 2. Na porta administrativa (9090), aceita apenas /internal/admin/** autenticado via X-Admin-Key
        if (isAdminPort) {
            if (!isAdminPath) {
                log.warn("Shell audit [ADMIN_PORT_INVALID_PATH]: method={}, path={}, remoteAddr={}",
                        request.getMethod(), safeUri, request.getRemoteAddr());
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }

            String providedKey = request.getHeader(ADMIN_KEY_HEADER);
            if (!tokenManager.isValidToken(providedKey)) {
                log.warn("Shell audit [ADMIN_API_UNAUTHORIZED]: method={}, path={}, remoteAddr={}",
                        request.getMethod(), safeUri, request.getRemoteAddr());
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/problem+json");
                response.getWriter().write("""
                        {
                          "type": "/errors/invalid-admin-key",
                          "title": "Unauthorized",
                          "status": 401,
                          "detail": "Missing or invalid X-Admin-Key header.",
                          "instance": "%s",
                          "code": "INVALID_ADMIN_KEY"
                        }
                        """.formatted(safeUri));
                return;
            }

            var authentication = new UsernamePasswordAuthenticationToken(
                    "admin-shell",
                    null,
                    List.of(new SimpleGrantedAuthority(Permission.ROLE_ADMIN.name()))
            );
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }
}