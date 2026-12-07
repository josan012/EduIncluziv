package md.eduincluziv.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

class AuthRateLimitFilterTest {
    @Test
    void passwordChangeIsRateLimited() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(new FixedWindowRateLimiter(Clock.systemUTC()),
                new ObjectMapper(), true);
        for (int i = 0; i < 10; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request("PUT", "/api/v1/auth/password"), response, new MockFilterChain());
            assertNull(response.getHeader("Retry-After"));
        }

        MockHttpServletResponse limited = new MockHttpServletResponse();
        filter.doFilter(request("PUT", "/api/v1/auth/password"), limited, new MockFilterChain());

        assertEquals(429, limited.getStatus());
        assertEquals("900", limited.getHeader("Retry-After"));
    }

    @Test
    void dashboardGetLimitIsAppliedBeforeAuthenticationAndAllowsOnly120PerMinute() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(new FixedWindowRateLimiter(Clock.systemUTC()),
                new ObjectMapper(), true);
        for (int i = 0; i < 120; i++) {
            MockHttpServletRequest request = request("/api/v1/dashboard");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertNull(response.getHeader("Retry-After"));
        }

        MockHttpServletResponse limited = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/dashboard"), limited, new MockFilterChain());

        assertEquals(429, limited.getStatus());
        assertEquals("60", limited.getHeader("Retry-After"));
        assertTrue(limited.getContentAsString().contains("RATE_LIMITED"));
    }

    private MockHttpServletRequest request(String uri) {
        return request("GET", uri);
    }

    private MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr("192.0.2.10");
        return request;
    }
}
