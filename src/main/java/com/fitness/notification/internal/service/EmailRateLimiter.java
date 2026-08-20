package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * docs/12 §12.5: at most twenty emails to one person per hour.
 *
 * <p>Counts <em>emails</em>, not notifications. A digest covering thirty events left as one message
 * and costs one — counting rows would let a busy morning silence somebody for the rest of the day.
 *
 * <p>Over the limit the delivery is deferred rather than failed: it goes back to sleep until the
 * oldest email in the window falls out of it, and keeps all five of its attempts for the things
 * that actually go wrong.
 */
@Component
@RequiredArgsConstructor
public class EmailRateLimiter {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final NotificationDeliveryRepository deliveries;
    private final NotificationProperties properties;

    /** Empty when the message may go now; otherwise when to try again. */
    public Optional<Instant> retryAfter(UUID recipientUserId, Instant now) {
        Instant windowStart = now.minus(WINDOW);
        long sent = deliveries.countBatchesSentSince(recipientUserId, Channel.EMAIL, windowStart);
        if (sent < properties.hourlyEmailLimit()) {
            return Optional.empty();
        }
        @Nullable Instant oldest = deliveries.oldestSendSince(recipientUserId, Channel.EMAIL, windowStart);
        Instant releaseAt = oldest == null ? now.plus(WINDOW) : oldest.plus(WINDOW);
        return Optional.of(releaseAt.isAfter(now) ? releaseAt : now.plusSeconds(60));
    }
}
