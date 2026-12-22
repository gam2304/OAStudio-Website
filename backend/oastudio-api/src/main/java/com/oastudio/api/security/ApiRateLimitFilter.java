package com.oastudio.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

/**
 * Caps every client IP (IPv6: per /64) at a fixed number of API requests per minute, so one
 * client or bot can't flood the API or the database. Runs before the security chain, so
 * unauthenticated floods are cut off too.
 */
// shortcut: in-memory, so counts reset on restart and are not shared between instances; move to Redis if the API ever runs on more than one instance.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private final int maxPerMinute;
    private final Clock clock;
    private final Map<String, Integer> counts = new HashMap<>();
    private Instant window;

    @Autowired
    public ApiRateLimitFilter(@Value("${app.rate-limit.requests-per-minute:120}") int maxPerMinute) {
        this(maxPerMinute, Clock.systemUTC());
    }

    ApiRateLimitFilter(int maxPerMinute, Clock clock) {
        this.maxPerMinute = maxPerMinute;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        // CORS preflights are sent by the browser, not the app, so they don't count
        if (HttpMethod.OPTIONS.matches(request.getMethod()) || allow(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        response.setHeader("Retry-After", "60");
        JsonSecurityErrorHandler.write(response, HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests, please try again in a minute");
    }

    synchronized boolean allow(String remoteAddr) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        // Fixed one-minute windows: dropping the whole map each minute keeps memory bounded.
        if (!now.equals(window)) {
            counts.clear();
            window = now;
        }
        return counts.merge(ClientIp.key(remoteAddr), 1, Integer::sum) <= maxPerMinute;
    }
}
