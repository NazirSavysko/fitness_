package com.fitness.auth.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Brute-force counters, in memory and nowhere else.
 *
 * <p>They do not survive a restart, which is accepted: a table would add write load on the hottest
 * path of the application to protect against an attacker who can already wait fifteen minutes.
 */
@Component
@RequiredArgsConstructor
public class LoginAttemptGuard {

    static final int MAX_ACCOUNT_FAILURES = 10;
    static final int MAX_ADDRESS_FAILURES = 30;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Counter> accounts = new ConcurrentHashMap<>();
    private final Map<String, Counter> addresses = new ConcurrentHashMap<>();
    private final Clock clock;

    public boolean isBlocked(String email, @Nullable String ipAddress) {
        Instant now = clock.instant();
        return exceeded(accounts.get(key(email)), MAX_ACCOUNT_FAILURES, now)
                || (ipAddress != null && exceeded(addresses.get(ipAddress), MAX_ADDRESS_FAILURES, now));
    }

    public void recordFailure(String email, @Nullable String ipAddress) {
        Instant now = clock.instant();
        increment(accounts, key(email), now);
        if (ipAddress != null) {
            increment(addresses, ipAddress, now);
        }
    }

    public void recordSuccess(String email) {
        accounts.remove(key(email));
    }

    private void increment(Map<String, Counter> counters, String key, Instant now) {
        counters.compute(key, (ignored, counter) -> {
            if (counter == null || counter.isStale(now)) {
                return new Counter(now);
            }
            counter.failures().incrementAndGet();
            return counter;
        });
        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(entry -> entry.getValue().isStale(now));
        }
    }

    private static boolean exceeded(@Nullable Counter counter, int limit, Instant now) {
        return counter != null && !counter.isStale(now) && counter.failures().get() >= limit;
    }

    private static String key(String email) {
        return email.strip().toLowerCase(java.util.Locale.ROOT);
    }

    private record Counter(Instant firstFailureAt, AtomicInteger failures) {

        Counter(Instant firstFailureAt) {
            this(firstFailureAt, new AtomicInteger(1));
        }

        boolean isStale(Instant now) {
            return firstFailureAt.plus(WINDOW).isBefore(now);
        }
    }
}
