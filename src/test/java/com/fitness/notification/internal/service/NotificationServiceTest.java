package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.configuration.properties.ApplicationUrlProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationDelivery;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import com.fitness.notification.internal.repository.NotificationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one road from an event to a queued email, and the four ways it can end in nothing.
 */
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();
    private static final UUID SUBJECT = UUID.randomUUID();

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final NotificationDeliveryRepository deliveries = mock(NotificationDeliveryRepository.class);
    private final RecipientResolver recipients = mock(RecipientResolver.class);
    private final NotificationSettingsService settings = mock(NotificationSettingsService.class);
    private final DeliverySchedule schedule = mock(DeliverySchedule.class);

    private final NotificationService service = new NotificationService(
            notifications,
            deliveries,
            recipients,
            settings,
            schedule,
            new ApplicationUrlProperties("https://fitness.example.com", "https://app.example.com"),
            JsonMapper.builder().build(),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void reachableAndWilling() {
        when(recipients.resolve(any(), any(), any())).thenReturn(Optional.of(
                new Recipient(USER, "ada@example.test", "Ада", "ru")));
        when(settings.wants(any(), any())).thenReturn(true);
        when(notifications.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(schedule.releaseAt(any(), any(), any())).thenReturn(NOW);
    }

    @Test
    void aWantedNotificationIsWrittenWithADeliveryForEmail() {
        assertThat(service.submit(request())).isPresent();

        ArgumentCaptor<Notification> written = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).saveAndFlush(written.capture());
        assertThat(written.getValue().recipientUserId()).isEqualTo(USER);
        assertThat(written.getValue().language()).isEqualTo("ru");
        assertThat(written.getValue().createdAt()).isEqualTo(NOW);

        ArgumentCaptor<NotificationDelivery> queued =
                ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveries).save(queued.capture());
        assertThat(queued.getValue().channel()).isEqualTo(Channel.EMAIL);
        assertThat(queued.getValue().notBefore()).isEqualTo(NOW);
    }

    /** docs/12 §12.4: built from meaning, so a republished event collides with what it produced. */
    @Test
    void theIdempotencyKeyIsTypeRecipientAndSubject() {
        service.submit(request());

        ArgumentCaptor<Notification> written = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).saveAndFlush(written.capture());
        assertThat(written.getValue().idempotencyKey())
                .isEqualTo("PLAN_ASSIGNED:" + USER + ":" + SUBJECT);
    }

    @Test
    @DisplayName("The same event twice produces one notification")
    void aSecondArrivalOfTheSameEventWritesNothing() {
        Notification alreadyWritten = new Notification(
                UUID.randomUUID(), USER, NotificationType.PLAN_ASSIGNED, "{}",
                "PLAN_ASSIGNED:" + USER + ":" + SUBJECT, "ru", NOW);
        when(notifications.findByIdempotencyKey(any())).thenReturn(Optional.of(alreadyWritten));

        assertThat(service.submit(request())).contains(alreadyWritten.id());

        verify(notifications, never()).saveAndFlush(any());
        verify(deliveries, never()).save(any());
    }

    @Test
    void anUnreachableRecipientProducesNothingAtAll() {
        when(recipients.resolve(any(), any(), any())).thenReturn(Optional.empty());

        assertThat(service.submit(request())).isEmpty();
        verify(notifications, never()).saveAndFlush(any());
    }

    @Test
    void aTypeThatWasSwitchedOffProducesNothing() {
        when(settings.wants(USER, NotificationType.PLAN_ASSIGNED)).thenReturn(false);

        assertThat(service.submit(request())).isEmpty();
        verify(notifications, never()).saveAndFlush(any());
    }

    /**
     * docs/52 §7: the address in a link comes from configuration. Nothing in this module ever looks
     * at a request, so a forged {@code Host} header has nothing to reach.
     */
    @Test
    void theApplicationAddressInThePayloadComesFromConfiguration() {
        service.submit(request());

        ArgumentCaptor<Notification> written = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).saveAndFlush(written.capture());
        assertThat(written.getValue().payload()).contains("https://fitness.example.com");
    }

    @Test
    void theReleaseTimeIsWhateverTheScheduleSays() {
        Instant later = NOW.plusSeconds(900);
        when(schedule.releaseAt(USER, NotificationType.PLAN_ASSIGNED, NOW)).thenReturn(later);

        service.submit(request());

        ArgumentCaptor<NotificationDelivery> queued =
                ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveries, times(1)).save(queued.capture());
        assertThat(queued.getValue().notBefore()).isEqualTo(later);
    }

    private static NotificationRequest request() {
        return NotificationRequest.to(USER, NotificationType.PLAN_ASSIGNED, SUBJECT)
                .with("planName", "Push/Pull")
                .with("otherPartyName", "Ада")
                .build();
    }
}
