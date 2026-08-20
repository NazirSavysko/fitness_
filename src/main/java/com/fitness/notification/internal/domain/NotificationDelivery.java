package com.fitness.notification.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One attempt to reach one person over one channel, and the record of how it went.
 *
 * <p>docs/12 §12.4: five attempts at growing intervals, then marked undelivered with the error kept.
 * The row is never removed — docs/21 §21.1 keeps delivery history when the account goes, because it
 * is a journal and answering "did that email ever leave?" a year later is the only reason to have
 * one.
 */
@Entity
@Table(schema = "notification_data", name = "notification_delivery")
public class NotificationDelivery {

    /** docs/12 §12.4. */
    public static final int MAXIMUM_ATTEMPTS = 5;

    /**
     * The wait before each retry: one minute, then five, fifteen, an hour. Four gaps because the
     * fifth failure is the last one and nothing follows it.
     */
    private static final List<Duration> BACKOFF = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1));

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false, updatable = false)
    private Notification notification;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false, length = 16)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private DeliveryStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "not_before", nullable = false)
    private Instant notBefore;

    @Nullable
    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Nullable
    @Column(name = "sent_at")
    private Instant sentAt;

    @Nullable
    @Column(name = "sent_batch_id")
    private UUID sentBatchId;

    @Nullable
    @Column(name = "error", length = 1000)
    private String error;

    protected NotificationDelivery() {
    }

    public NotificationDelivery(UUID id, Notification notification, Channel channel, Instant notBefore) {
        this.id = Objects.requireNonNull(id, "id");
        this.notification = Objects.requireNonNull(notification, "notification");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.notBefore = Objects.requireNonNull(notBefore, "notBefore");
        this.status = DeliveryStatus.QUEUED;
        this.attempts = 0;
    }

    /** One email carried this delivery and every other one sharing the batch id. */
    public void markSent(UUID batchId, Instant now) {
        this.status = DeliveryStatus.SENT;
        this.attempts = attempts + 1;
        this.lastAttemptAt = now;
        this.sentAt = now;
        this.sentBatchId = Objects.requireNonNull(batchId, "batchId");
        this.error = null;
    }

    /**
     * The attempt failed. Below the limit it goes back into the queue after a longer wait than last
     * time; at the limit it stops, keeping the reason.
     */
    public void markFailed(String reason, Instant now) {
        this.attempts = attempts + 1;
        this.lastAttemptAt = now;
        this.error = truncate(reason);
        if (attempts >= MAXIMUM_ATTEMPTS) {
            this.status = DeliveryStatus.FAILED;
            return;
        }
        this.status = DeliveryStatus.QUEUED;
        this.notBefore = now.plus(BACKOFF.get(Math.min(attempts - 1, BACKOFF.size() - 1)));
    }

    /**
     * Puts the delivery back to sleep without spending an attempt.
     *
     * <p>Used when nothing went wrong and there is simply no allowance left this hour (docs/12
     * §12.5). Counting that as a failure would use up the five attempts of a busy afternoon and
     * throw the mail away.
     */
    public void deferUntil(Instant releaseAt) {
        this.notBefore = Objects.requireNonNull(releaseAt, "releaseAt");
    }

    public UUID id() {
        return id;
    }

    public Notification notification() {
        return notification;
    }

    public Channel channel() {
        return channel;
    }

    public DeliveryStatus status() {
        return status;
    }

    public int attempts() {
        return attempts;
    }

    public Instant notBefore() {
        return notBefore;
    }

    public @Nullable Instant lastAttemptAt() {
        return lastAttemptAt;
    }

    public @Nullable Instant sentAt() {
        return sentAt;
    }

    public @Nullable UUID sentBatchId() {
        return sentBatchId;
    }

    public @Nullable String error() {
        return error;
    }

    private static String truncate(String reason) {
        String cleaned = reason.isBlank() ? "Delivery failed without a reported reason" : reason;
        return cleaned.length() <= 1000 ? cleaned : cleaned.substring(0, 1000);
    }
}
