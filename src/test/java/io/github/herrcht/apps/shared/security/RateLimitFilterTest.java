package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.security.ratelimit.InMemoryRateLimitStore;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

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
        properties.getRateLimit().setWarnOnPrivateIp(false);

        filter = new RateLimitFilter(properties, new InMemoryRateLimitStore());
        filterChain = mock(FilterChain.class);
    }

    @Test
    @DisplayName("Should rate limit by remoteAddr regardless of raw X-Forwarded-For header (native proxy strategy)")
    void shouldRateLimitByRemoteAddrIgnoringRawForwardedHeader() throws Exception {
        for (int i = 1; i <= 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/ping");
            req.setRemoteAddr("200.10.20.30");
            req.addHeader("X-Forwarded-For", "8.8.8." + i); // Spoof attempt
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, filterChain);
            assertEquals(200, res.getStatus());
            assertEquals("2", res.getHeader("X-RateLimit-Limit"));
            assertEquals(String.valueOf(2 - i), res.getHeader("X-RateLimit-Remaining"));
        }

        // 3rd request from same remoteAddr must be blocked despite changing X-Forwarded-For
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/ping");
        blockedReq.setRemoteAddr("200.10.20.30");
        blockedReq.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();

        filter.doFilter(blockedReq, blockedRes, filterChain);

        assertEquals(429, blockedRes.getStatus());
        assertEquals("0", blockedRes.getHeader("X-RateLimit-Remaining"));
        assertTrue(blockedRes.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
        verify(filterChain, times(2)).doFilter(any(), any());
    }

    @Test
    @DisplayName("Should track separate buckets per resolved remoteAddr")
    void shouldIsolateBucketsByRemoteAddr() throws Exception {
        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/ping");
        req1.setRemoteAddr("198.51.100.42");
        MockHttpServletResponse res1 = new MockHttpServletResponse();

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/ping");
        req2.setRemoteAddr("198.51.100.43");
        MockHttpServletResponse res2 = new MockHttpServletResponse();

        filter.doFilter(req1, res1, filterChain);
        filter.doFilter(req2, res2, filterChain);

        assertEquals(200, res1.getStatus());
        assertEquals("1", res1.getHeader("X-RateLimit-Remaining"));
        assertEquals(200, res2.getStatus());
        assertEquals("1", res2.getHeader("X-RateLimit-Remaining"));
        verify(filterChain, times(2)).doFilter(any(), any());
    }

    @Test
    @DisplayName("Should still apply rate limiting even when warnOnPrivateIp is enabled on internal IP")
    void shouldApplyRateLimitWhenWarnOnPrivateIpEnabled() throws Exception {
        properties.getRateLimit().setWarnOnPrivateIp(true);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/ping");
        req.setRemoteAddr("172.18.0.1");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertEquals(200, res.getStatus());
        assertEquals("2", res.getHeader("X-RateLimit-Limit"));
        assertEquals("1", res.getHeader("X-RateLimit-Remaining"));
        verify(filterChain).doFilter(req, res);
    }

    @Test
    @DisplayName("Should skip filtering for non-API routes")
    void shouldSkipNonApiPaths() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/ws/chat");
        req.setRemoteAddr("200.10.20.30");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertNull(res.getHeader("X-RateLimit-Limit"));
        verify(filterChain).doFilter(req, res);
    }
}