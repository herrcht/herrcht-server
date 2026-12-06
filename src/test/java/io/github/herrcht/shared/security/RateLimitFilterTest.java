package io.github.herrcht.shared.security;

import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.security.ratelimit.InMemoryRateLimitStore;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RateLimitFilterTest {

    private ServerProperties properties;
    private RateLimitFilter filter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        properties = new ServerProperties();
        properties.getRateLimit().setEnabled(true);
        properties.getRateLimit().setRequestsPerMinute(2);
        properties.getRateLimit().setTrustedProxies(List.of("172.16.0.0/12"));

        filter = new RateLimitFilter(properties, new InMemoryRateLimitStore());
        filterChain = mock(FilterChain.class);
    }

    @Test
    @DisplayName("Should ignore X-Forwarded-For when remoteAddr is not a trusted proxy (anti-spoofing)")
    void shouldIgnoreForwardedHeaderFromUntrustedClient() throws Exception {
        for (int i = 1; i <= 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/ping");
            req.setRemoteAddr("200.10.20.30");
            req.addHeader("X-Forwarded-For", "8.8.8." + i); // Spoof attempt
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, filterChain);
            assertEquals(200, res.getStatus());
        }

        // 3rd request from same real IP must be blocked despite changing X-Forwarded-For
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/v1/ping");
        blockedReq.setRemoteAddr("200.10.20.30");
        blockedReq.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();

        filter.doFilter(blockedReq, blockedRes, filterChain);

        assertEquals(429, blockedRes.getStatus());
        assertTrue(blockedRes.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
        verify(filterChain, times(2)).doFilter(any(), any());
    }

    @Test
    @DisplayName("Should extract real client IP when coming through trusted proxy")
    void shouldUseForwardedIpFromTrustedProxy() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/ping");
        req.setRemoteAddr("172.18.0.2"); // Docker proxy
        req.addHeader("X-Forwarded-For", "198.51.100.42, 172.18.0.2");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertEquals(200, res.getStatus());
        assertEquals("2", res.getHeader("X-RateLimit-Limit"));
        assertEquals("1", res.getHeader("X-RateLimit-Remaining"));
        verify(filterChain).doFilter(req, res);
    }

    @Test
    @DisplayName("Should skip rate limiting when trusted proxy sends missing or internal-only X-Forwarded-For")
    void shouldSkipRateLimitOnProxyMisconfiguration() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/ping");
            req.setRemoteAddr("172.18.0.1");
            req.addHeader("X-Forwarded-For", "172.18.0.1"); // Misconfigured Docker bridge without IPv6
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, filterChain);
            assertEquals(200, res.getStatus());
            assertNull(res.getHeader("X-RateLimit-Limit"));
        }

        verify(filterChain, times(5)).doFilter(any(), any());
    }
}