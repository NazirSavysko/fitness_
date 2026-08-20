package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/12 §12.5: twenty emails to one person per hour, counted as emails rather than as events. */
class EmailRateLimiterTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final NotificationDeliveryRepository deliveries = mock(NotificationDeliveryRepository.class);
    private final EmailRateLimiter limiter = new EmailRateLimiter(
            deliveries,
            new NotificationProperties(20, Duration.ofHours(24), 100, "/verify-email", "/reset-password"));

    @Test
    void belowTheLimitTheMessageGoesNow() {
        when(deliveries.countBatchesSentSince(eq(USER), eq(Channel.EMAIL), any())).thenReturn(19L);

        assertThat(limiter.retryAfter(USER, NOW)).isEmpty();
    }

    @Test
    @DisplayName("At the limit the message waits until the oldest email falls out of the hour")
    void atTheLimitItWaitsForTheWindowToMove() {
        Instant oldest = NOW.minusSeconds(3000);
        when(deliveries.countBatchesSentSince(eq(USER), eq(Channel.EMAIL), any())).thenReturn(20L);
        when(deliveries.oldestSendSince(eq(USER), eq(Channel.EMAIL), any())).thenReturn(oldest);

        assertThat(limiter.retryAfter(USER, NOW)).contains(oldest.plus(Duration.ofHours(1)));
    }

    /** Never a release time in the past: that would spin the queue rather than pause it. */
    @Test
    void aReleaseTimeIsAlwaysInTheFuture() {
        when(deliveries.countBatchesSentSince(eq(USER), eq(Channel.EMAIL), any())).thenReturn(25L);
        when(deliveries.oldestSendSince(eq(USER), eq(Channel.EMAIL), any())).thenReturn(null);

        assertThat(limiter.retryAfter(USER, NOW)).hasValueSatisfying(release ->
                assertThat(release).isAfter(NOW));
    }
}
