package com.fitness.notification.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/12 §12.4: growing intervals, at most five attempts, then undelivered with the reason kept. */
class NotificationDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");

    @Test
    void theWaitBetweenAttemptsGrows() {
        NotificationDelivery delivery = queued();

        delivery.markFailed("connection refused", NOW);
        assertThat(delivery.notBefore()).isEqualTo(NOW.plusSeconds(60));

        delivery.markFailed("connection refused", NOW);
        assertThat(delivery.notBefore()).isEqualTo(NOW.plusSeconds(300));

        delivery.markFailed("connection refused", NOW);
        assertThat(delivery.notBefore()).isEqualTo(NOW.plusSeconds(900));

        delivery.markFailed("connection refused", NOW);
        assertThat(delivery.notBefore()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.QUEUED);
    }

    @Test
    @DisplayName("The fifth failure is the last, and the reason survives it")
    void afterFiveAttemptsItIsMarkedUndelivered() {
        NotificationDelivery delivery = queued();

        for (int attempt = 0; attempt < NotificationDelivery.MAXIMUM_ATTEMPTS; attempt++) {
            delivery.markFailed("mailbox full", NOW);
        }

        assertThat(delivery.attempts()).isEqualTo(5);
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(delivery.error()).isEqualTo("mailbox full");
        assertThat(delivery.sentAt()).isNull();
    }

    /** Everything that left in one email shares its batch id, which is what the hourly cap counts. */
    @Test
    void aSentDeliveryRecordsWhenAndInWhichEmail() {
        NotificationDelivery delivery = queued();
        UUID batch = UUID.randomUUID();

        delivery.markSent(batch, NOW);

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.SENT);
        assertThat(delivery.sentAt()).isEqualTo(NOW);
        assertThat(delivery.sentBatchId()).isEqualTo(batch);
        assertThat(delivery.error()).isNull();
    }

    /** Running out of allowance is not a failure: it must not consume one of the five attempts. */
    @Test
    void deferringDoesNotSpendAnAttempt() {
        NotificationDelivery delivery = queued();

        delivery.deferUntil(NOW.plusSeconds(1800));

        assertThat(delivery.attempts()).isZero();
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.QUEUED);
        assertThat(delivery.notBefore()).isEqualTo(NOW.plusSeconds(1800));
    }

    private static NotificationDelivery queued() {
        Notification notification = new Notification(
                UUID.randomUUID(),
                UUID.randomUUID(),
                NotificationType.MESSAGE_RECEIVED,
                "{}",
                "MESSAGE_RECEIVED:x:y",
                "en",
                NOW);
        return new NotificationDelivery(UUID.randomUUID(), notification, Channel.EMAIL, NOW);
    }
}
