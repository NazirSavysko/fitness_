package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The three waits of docs/12 §12.2 and §12.5, all of them one column. */
class DeliveryScheduleTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();
    private static final List<NotificationType> MESSAGES = List.of(NotificationType.MESSAGE_RECEIVED);

    private final NotificationDeliveryRepository deliveries = mock(NotificationDeliveryRepository.class);
    private final NotificationSettingsService settings = mock(NotificationSettingsService.class);
    private final DeliverySchedule schedule = new DeliverySchedule(
            deliveries,
            settings,
            new NotificationProperties(20, Duration.ofHours(24), 100, "/verify-email", "/reset-password"));

    @Test
    void anOrdinaryNotificationLeavesNow() {
        assertThat(schedule.releaseAt(USER, NotificationType.PLAN_ASSIGNED, NOW)).isEqualTo(NOW);
    }

    @Test
    void theFirstMessageOfAQuietDayLeavesNow() {
        when(deliveries.earliestQueuedFor(USER, MESSAGES)).thenReturn(null);
        when(deliveries.latestReleasedFor(USER, MESSAGES)).thenReturn(null);

        assertThat(schedule.releaseAt(USER, NotificationType.MESSAGE_RECEIVED, NOW)).isEqualTo(NOW);
    }

    /** docs/12 §12.5: no more often than once a quarter of an hour, measured from the last email. */
    @Test
    void aMessageSoonAfterTheLastEmailWaitsOutTheWindow() {
        when(deliveries.earliestQueuedFor(USER, MESSAGES)).thenReturn(null);
        when(deliveries.latestReleasedFor(USER, MESSAGES)).thenReturn(NOW.minusSeconds(60));

        assertThat(schedule.releaseAt(USER, NotificationType.MESSAGE_RECEIVED, NOW))
                .isEqualTo(NOW.minusSeconds(60).plusSeconds(900));
    }

    @Test
    @DisplayName("A second message inside the window joins the email already queued")
    void aMessageInsideTheWindowJoinsThePendingBatch() {
        Instant pending = NOW.plusSeconds(600);
        when(deliveries.earliestQueuedFor(USER, MESSAGES)).thenReturn(pending);

        assertThat(schedule.releaseAt(USER, NotificationType.MESSAGE_RECEIVED, NOW)).isEqualTo(pending);
    }

    @Test
    void aWindowThatHasAlreadyPassedDoesNotDelayAnything() {
        when(deliveries.earliestQueuedFor(USER, MESSAGES)).thenReturn(null);
        when(deliveries.latestReleasedFor(USER, MESSAGES)).thenReturn(NOW.minusSeconds(3600));

        assertThat(schedule.releaseAt(USER, NotificationType.MESSAGE_RECEIVED, NOW)).isEqualTo(NOW);
    }

    /** docs/12 §12.2: a digest instead of separate emails, at most one a day. */
    @Test
    void inDigestModeAnOptionalNotificationWaitsForTheNextSummary() {
        when(settings.digestMode(USER)).thenReturn(true);
        when(deliveries.earliestQueuedFor(eq(USER), any())).thenReturn(null);

        assertThat(schedule.releaseAt(USER, NotificationType.PLAN_ASSIGNED, NOW))
                .isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void inDigestModeEverythingAccumulatesIntoTheSameSummary() {
        Instant summary = NOW.plusSeconds(3600);
        when(settings.digestMode(USER)).thenReturn(true);
        when(deliveries.earliestQueuedFor(eq(USER), any())).thenReturn(summary);

        assertThat(schedule.releaseAt(USER, NotificationType.VIDEO_EXPIRING, NOW)).isEqualTo(summary);
    }

    /** A verification link is never held back by a preference about volume. */
    @Test
    void digestModeDoesNotDelayASecurityNotification() {
        when(settings.digestMode(USER)).thenReturn(true);

        assertThat(schedule.releaseAt(USER, NotificationType.ACCOUNT_VERIFICATION, NOW)).isEqualTo(NOW);
        assertThat(schedule.releaseAt(USER, NotificationType.PASSWORD_RESET, NOW)).isEqualTo(NOW);
    }
}
