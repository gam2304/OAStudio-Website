package com.oastudio.api.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ApiRateLimitFilterTest {

    private Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private final ApiRateLimitFilter filter = new ApiRateLimitFilter(3, new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    });

    private int send(String method, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/public/projects");
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void requestOverTheLimitGets429WithJsonBody() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(send("GET", "1.1.1.1")).isEqualTo(200);
        }
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/projects");
        request.setRemoteAddr("1.1.1.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
        assertThat(response.getContentAsString()).contains("\"status\":429");
    }

    @Test
    void otherIpsAreNotAffected() throws Exception {
        for (int i = 0; i < 4; i++) {
            send("GET", "1.1.1.1");
        }
        assertThat(send("GET", "2.2.2.2")).isEqualTo(200);
    }

    @Test
    void allowedAgainInTheNextMinute() throws Exception {
        for (int i = 0; i < 4; i++) {
            send("GET", "1.1.1.1");
        }
        now = now.plusSeconds(60);
        assertThat(send("GET", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void ipv6AddressesInOneSlash64ShareTheLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            send("GET", "2001:db8:1:2::" + (i + 1));
        }
        assertThat(send("GET", "2001:db8:1:2:abcd::1")).isEqualTo(429);
    }

    @Test
    void corsPreflightsDoNotCount() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(send("OPTIONS", "1.1.1.1")).isEqualTo(200);
        }
        assertThat(send("GET", "1.1.1.1")).isEqualTo(200);
    }
}
