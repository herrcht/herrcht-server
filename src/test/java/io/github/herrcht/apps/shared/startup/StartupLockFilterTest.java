package io.github.herrcht.apps.shared.startup;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class StartupLockFilterTest {

    @Test
    @DisplayName("Should block protected API routes with 503 while starting, allowing version, status and ping")
    void shouldEnforceStartupLockRules() throws Exception {
        ServerReadinessService readiness = new ServerReadinessService();
        StartupLockFilter filter = new StartupLockFilter(readiness);
        FilterChain chain = mock(FilterChain.class);

        // Allowed routes during startup
        for (String allowed : new String[]{"/api/version", "/api/status", "/api/ping"}) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", allowed);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus(), "Expected allowed route: " + allowed);
        }
        verify(chain, times(3)).doFilter(any(), any());

        // Blocked route during startup -> 503 RFC 9457
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/v1/planets/capital");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, chain);

        assertEquals(503, blockedRes.getStatus());
        assertTrue(blockedRes.getContentAsString().contains("SERVER_STARTING"));
        verify(chain, times(3)).doFilter(any(), any());

        // Once ready -> all routes pass through
        readiness.markReady();
        filter.doFilter(blockedReq, new MockHttpServletResponse(), chain);
        verify(chain, times(4)).doFilter(any(), any());
    }
}