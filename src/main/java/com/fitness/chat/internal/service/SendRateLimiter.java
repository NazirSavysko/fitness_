package com.fitness.chat.internal.service;

import com.fitness.configuration.properties.ChatProperties;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * docs/10 §10.4: thirty messages a minute per person.
 *
 * <p>In memory and nowhere else, the same trade the brute-force counter in {@code auth} makes. A
 * table would add a write to every message to defend against somebody who can simply wait a minute,
 * and the counters not surviving a restart costs nothing worth having.
 *
 * <p>Per user rather than per conversation, because the limit is about a person flooding, and a
 * person with thirty clients could otherwise flood thirty conversations at once.
 */
@Component
@RequiredArgsConstructor
class SendRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    /** Bounded so an idle process cannot accumulate a counter per user who ever sent a message. */
    private static final int MAX_TRACKED = 10_000;

    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();
    private final ChatProperties limits;
    private final Clock clock;

    /** Counts this send and refuses it if the window is already full. */
    void recordSend(UUID userId) {
        Instant now = clock.instant();
        Window window = windows.compute(userId, (ignored, current) ->
                current == null || current.isStale(now) ? new Window(now) : current.increment());
        if (window.sends().get() > limits.messagesPerMinute()) {
            throw new TooManyRequestsException(
                    ErrorCode.MESSAGE_RATE_LIMITED,
                    "At most " + limits.messagesPerMinute() + " messages a minute");
        }
        if (windows.size() > MAX_TRACKED) {
            windows.entrySet().removeIf(entry -> entry.getValue().isStale(now));
        }
    }

    private record Window(Instant startedAt, AtomicInteger sends) {

        Window(Instant startedAt) {
            this(startedAt, new AtomicInteger(1));
        }

        Window increment() {
            sends.incrementAndGet();
            return this;
        }

        boolean isStale(@Nullable Instant now) {
            return now != null && startedAt.plus(WINDOW).isBefore(now);
        }
    }
}
