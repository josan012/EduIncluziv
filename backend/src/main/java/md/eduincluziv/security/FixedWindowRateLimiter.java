package md.eduincluziv.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class FixedWindowRateLimiter {

    private static final int MAX_KEYS = 10_000;
    private static final Duration CLEANUP_INTERVAL = Duration.ofSeconds(30);
    private final Map<String, Window> windows = new HashMap<>();
    private final Clock clock;
    private Instant nextCleanupAt = Instant.MIN;

    public FixedWindowRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean allow(String key, int limit, Duration duration) {
        Instant now = clock.instant();
        if (windows.size() >= MAX_KEYS && !now.isBefore(nextCleanupAt)) {
            removeExpired(now);
            nextCleanupAt = now.plus(CLEANUP_INTERVAL);
        }
        Window window = windows.get(key);
        if (window == null || !now.isBefore(window.startedAt().plus(window.duration()))) {
            if (window == null && windows.size() >= MAX_KEYS) {
                return false;
            }
            windows.put(key, new Window(now, 1, duration));
            return true;
        }
        if (window.count() >= limit) {
            return false;
        }
        windows.put(key, new Window(window.startedAt(), window.count() + 1, window.duration()));
        return true;
    }

    private void removeExpired(Instant now) {
        Iterator<Window> iterator = windows.values().iterator();
        while (iterator.hasNext()) {
            Window window = iterator.next();
            if (!now.isBefore(window.startedAt().plus(window.duration()))) {
                iterator.remove();
            }
        }
    }

    private record Window(Instant startedAt, int count, Duration duration) {
    }
}
