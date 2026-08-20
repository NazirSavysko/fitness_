package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.domain.DeliveryStatus;
import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationDelivery;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import com.fitness.notification.internal.template.RenderedMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The queue: what leaves together, what leaves alone, and what waits. */
class NotificationDispatcherTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final NotificationDeliveryRepository deliveries = mock(NotificationDeliveryRepository.class);
    private final RecipientResolver recipients = mock(RecipientResolver.class);
    private final NotificationRenderer renderer = mock(NotificationRenderer.class);
    private final EmailRateLimiter rateLimiter = mock(EmailRateLimiter.class);
    private final NotificationSender sender = mock(NotificationSender.class);

    private final NotificationDispatcher dispatcher = new NotificationDispatcher(
            deliveries,
            recipients,
            renderer,
            rateLimiter,
            List.of(sender),
            new NotificationProperties(20, Duration.ofHours(24), 100, "/verify-email", "/reset-password"),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void reachable() {
        when(sender.channel()).thenReturn(Channel.EMAIL);
        when(recipients.resolve(any(), any(), any())).thenReturn(Optional.of(
                new Recipient(USER, "ada@example.test", "Ада", "ru")));
        when(rateLimiter.retryAfter(any(), any())).thenReturn(Optional.empty());
        when(renderer.render(any(), any())).thenReturn(new RenderedMessage("s", "t", "<p>h</p>"));
        when(renderer.renderDigest(any(), any())).thenReturn(new RenderedMessage("d", "t", "<p>h</p>"));
    }

    /** docs/12 §12.2: several accumulated events, one email. */
    @Test
    void optionalNotificationsDueTogetherLeaveInOneEmail() {
        NotificationDelivery first = due(NotificationType.PLAN_ASSIGNED);
        NotificationDelivery second = due(NotificationType.MESSAGE_RECEIVED);
        given(first, second);

        assertThat(dispatcher.dispatchTo(USER, ids(first, second))).isEqualTo(1);

        verify(sender, times(1)).send(any(), any());
        verify(renderer).renderDigest(any(), any());
        assertThat(first.sentBatchId()).isEqualTo(second.sentBatchId()).isNotNull();
    }

    /**
     * Merging a password reset into a summary called "Your updates" would bury the one message
     * somebody is waiting for.
     */
    @Test
    @DisplayName("A security notification is always its own email")
    void securityNotificationsAreNeverMergedIntoADigest() {
        NotificationDelivery reset = due(NotificationType.PASSWORD_RESET);
        NotificationDelivery message = due(NotificationType.MESSAGE_RECEIVED);
        given(reset, message);

        assertThat(dispatcher.dispatchTo(USER, ids(reset, message))).isEqualTo(2);

        verify(sender, times(2)).send(any(), any());
        assertThat(reset.sentBatchId()).isNotEqualTo(message.sentBatchId());
    }

    /** docs/12 §12.5: over the hourly limit it waits, and keeps all five of its attempts. */
    @Test
    void overTheHourlyLimitTheDeliveryIsDeferredRatherThanFailed() {
        NotificationDelivery delivery = due(NotificationType.PLAN_ASSIGNED);
        given(delivery);
        Instant releaseAt = NOW.plusSeconds(1800);
        when(rateLimiter.retryAfter(USER, NOW)).thenReturn(Optional.of(releaseAt));

        assertThat(dispatcher.dispatchTo(USER, ids(delivery))).isZero();

        verify(sender, never()).send(any(), any());
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.QUEUED);
        assertThat(delivery.attempts()).isZero();
        assertThat(delivery.notBefore()).isEqualTo(releaseAt);
    }

    @Test
    void aFailedSendCountsAnAttemptAndKeepsTheReason() {
        NotificationDelivery delivery = due(NotificationType.PLAN_ASSIGNED);
        given(delivery);
        doThrow(new NotificationDeliveryException("smtp refused", new IllegalStateException()))
                .when(sender).send(any(), any());

        assertThat(dispatcher.dispatchTo(USER, ids(delivery))).isZero();

        assertThat(delivery.attempts()).isEqualTo(1);
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.QUEUED);
        assertThat(delivery.error()).isEqualTo("smtp refused");
    }

    /** The account was deleted between queueing and sending. Recorded, never sent. */
    @Test
    void aRecipientWhoBecameUnreachableIsNotWrittenTo() {
        NotificationDelivery delivery = due(NotificationType.PLAN_ASSIGNED);
        given(delivery);
        when(recipients.resolve(any(), any(), any())).thenReturn(Optional.empty());

        assertThat(dispatcher.dispatchTo(USER, ids(delivery))).isZero();

        verify(sender, never()).send(any(), any());
        assertThat(delivery.error()).isEqualTo("The recipient is no longer reachable");
    }

    /** Another instance got there first, or the release time moved. Either way, not now. */
    @Test
    void aDeliveryThatIsNoLongerDueIsLeftAlone() {
        NotificationDelivery delivery = due(NotificationType.PLAN_ASSIGNED);
        delivery.deferUntil(NOW.plusSeconds(60));
        given(delivery);

        assertThat(dispatcher.dispatchTo(USER, ids(delivery))).isZero();
        verify(sender, never()).send(any(), any());
    }

    @Test
    void oneNotificationOnItsOwnIsRenderedDirectlyRatherThanAsADigest() {
        NotificationDelivery delivery = due(NotificationType.PLAN_ASSIGNED);
        given(delivery);

        dispatcher.dispatchTo(USER, ids(delivery));

        verify(renderer).render(any(), any());
        verify(renderer, never()).renderDigest(any(), any());
    }

    private void given(NotificationDelivery... rows) {
        when(deliveries.findAllById(ids(rows))).thenReturn(List.of(rows));
    }

    private static List<UUID> ids(NotificationDelivery... rows) {
        return List.of(rows).stream().map(NotificationDelivery::id).toList();
    }

    private static NotificationDelivery due(NotificationType type) {
        Notification notification = new Notification(
                UUID.randomUUID(), USER, type, "{}", type + ":" + USER + ":" + UUID.randomUUID(),
                "ru", NOW);
        return new NotificationDelivery(UUID.randomUUID(), notification, Channel.EMAIL, NOW);
    }
}
