package com.oastudio.api.security;

import com.oastudio.api.exception.LoginLockedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Locks logins for 15 minutes:
 * - one client IP and username pair after 5 consecutive failures, so a stranger cannot lock
 *   the real owner out from another address;
 * - one client IP after 20 failures across any usernames, so one address cannot try a password on many accounts.
 * Unknown usernames are tracked too, so a lock does not reveal whether an account exists.
 */
// shortcut: in-memory, so locks reset on restart and are not shared between instances; move to the DB or Redis if the API ever runs on more than one instance.
@Component
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final int MAX_IP_FAILURES = 20;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    // Above this many tracked keys, entries that are not locked are dropped so the map stays bounded
    static final int MAX_TRACKED = 10_000;

    private record Attempts(int failures, Instant lockedUntil) {}

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    /**
     * Throws when locked; otherwise counts this attempt as a failure before the password is checked,
     * so a burst of concurrent guesses cannot all pass the check. Call recordSuccess when the password matches.
     */
    public void acquire(String clientIp, String username) {
        Instant now = clock.instant();
        if (attempts.size() > MAX_TRACKED) {
            attempts.values().removeIf(a -> a.lockedUntil() == null || !now.isBefore(a.lockedUntil()));
        }
        reserve(ipKey(clientIp), MAX_IP_FAILURES, now);
        reserve(pairKey(clientIp, username), MAX_FAILURES, now);
    }

    // Clears this pair and gives back the IP's count for this attempt; failures on other accounts stay counted.
    public void recordSuccess(String clientIp, String username) {
        attempts.remove(pairKey(clientIp, username));
        attempts.computeIfPresent(ipKey(clientIp), (k, a) -> {
            int failures = a.failures() - 1;
            if (failures <= 0) return null;
            return new Attempts(failures, failures >= MAX_IP_FAILURES ? a.lockedUntil() : null);
        });
    }

    // Atomic per key: the lock check and the count happen in one compute.
    private void reserve(String key, int max, Instant now) {
        attempts.compute(key, (k, a) -> {
            if (a != null && a.lockedUntil() != null && now.isBefore(a.lockedUntil())) {
                throw new LoginLockedException();
            }
            // A finished lock starts a fresh count.
            int failures = (a == null || a.lockedUntil() != null) ? 1 : a.failures() + 1;
            return new Attempts(failures, failures >= max ? now.plus(LOCK_DURATION) : null);
        });
    }

    private static String ipKey(String clientIp) {
        return "ip:" + ClientIp.key(clientIp);
    }

    private static String pairKey(String clientIp, String username) {
        String user = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return "user:" + ClientIp.key(clientIp) + "|" + user;
    }
}
