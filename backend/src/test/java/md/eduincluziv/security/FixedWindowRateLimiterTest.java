package md.eduincluziv.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FixedWindowRateLimiterTest {

    @Test
    void permitsOnlyConfiguredRequestsWithinAWindowAndResetsAfterExpiry() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(clock);

        assertTrue(limiter.allow("login:client", 2, Duration.ofMinutes(1)));
        assertTrue(limiter.allow("login:client", 2, Duration.ofMinutes(1)));
        assertFalse(limiter.allow("login:client", 2, Duration.ofMinutes(1)));
        now.set(now.get().plus(Duration.ofMinutes(1)));
        assertTrue(limiter.allow("login:client", 2, Duration.ofMinutes(1)));
    }

    @Test
    void reclaimsShortWindowKeysAtCapacityInsteadOfTreatingThemAsOneHourWindows() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(clock);

        for (int i = 0; i < 10_000; i++) {
            assertTrue(limiter.allow("dashboard:" + i, 120, Duration.ofMinutes(1)));
        }
        assertFalse(limiter.allow("dashboard:new", 120, Duration.ofMinutes(1)));

        now.set(now.get().plus(Duration.ofMinutes(1)));

        assertTrue(limiter.allow("dashboard:new", 120, Duration.ofMinutes(1)));
    }
}
