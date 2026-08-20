package com.fitness.notification.internal.repository;

import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.domain.DeliveryStatus;
import com.fitness.notification.internal.domain.NotificationDelivery;
import com.fitness.notification.internal.domain.NotificationType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, UUID> {

    /**
     * What the queue sweep of docs/21 §21.6 picks up: queued, due, oldest first.
     *
     * <p>The notification is joined in because every one of these rows is about to be rendered, and
     * a lazy load per row is the classic way to turn a minute's work into an hour's.
     */
    @Query("""
            SELECT delivery
              FROM NotificationDelivery delivery
              JOIN FETCH delivery.notification notification
             WHERE delivery.status = :status
               AND delivery.notBefore <= :now
             ORDER BY delivery.notBefore ASC, notification.createdAt ASC
            """)
    List<NotificationDelivery> findDue(
            @Param("status") DeliveryStatus status,
            @Param("now") Instant now,
            Pageable pageable);

    /**
     * How many separate emails this person has already been sent inside the window.
     *
     * <p>Counts batches rather than rows: a digest covering thirty events left as one email and
     * costs one against the cap of docs/12 §12.5.
     */
    @Query("""
            SELECT COUNT(DISTINCT delivery.sentBatchId)
              FROM NotificationDelivery delivery
             WHERE delivery.notification.recipientUserId = :recipientUserId
               AND delivery.channel = :channel
               AND delivery.sentAt >= :since
            """)
    long countBatchesSentSince(
            @Param("recipientUserId") UUID recipientUserId,
            @Param("channel") Channel channel,
            @Param("since") Instant since);

    /** The oldest email still inside the window, which is when the allowance next frees up. */
    @Query("""
            SELECT MIN(delivery.sentAt)
              FROM NotificationDelivery delivery
             WHERE delivery.notification.recipientUserId = :recipientUserId
               AND delivery.channel = :channel
               AND delivery.sentAt >= :since
            """)
    @Nullable
    Instant oldestSendSince(
            @Param("recipientUserId") UUID recipientUserId,
            @Param("channel") Channel channel,
            @Param("since") Instant since);

    /**
     * The moment the next email of these types is already due to go out, or {@code null} when none
     * is waiting.
     *
     * <p>How a batch is joined rather than started. A second chat notification inside the window of
     * docs/12 §12.5 takes the release time of the one already queued, so both leave in the same
     * email instead of one starting a window of its own.
     */
    @Query("""
            SELECT MIN(delivery.notBefore)
              FROM NotificationDelivery delivery
             WHERE delivery.notification.recipientUserId = :recipientUserId
               AND delivery.notification.type IN :types
               AND delivery.status = com.fitness.notification.internal.domain.DeliveryStatus.QUEUED
            """)
    @Nullable
    Instant earliestQueuedFor(
            @Param("recipientUserId") UUID recipientUserId,
            @Param("types") Collection<NotificationType> types);

    /**
     * When the last email of these types was released, or {@code null} if there has never been one.
     *
     * <p>What the window is measured from once nothing is queued, so "no more often than once every
     * fifteen minutes" is counted from the previous email rather than from the previous message.
     */
    @Query("""
            SELECT MAX(delivery.notBefore)
              FROM NotificationDelivery delivery
             WHERE delivery.notification.recipientUserId = :recipientUserId
               AND delivery.notification.type IN :types
               AND delivery.status <> com.fitness.notification.internal.domain.DeliveryStatus.QUEUED
            """)
    @Nullable
    Instant latestReleasedFor(
            @Param("recipientUserId") UUID recipientUserId,
            @Param("types") Collection<NotificationType> types);

    /**
     * docs/21 §21.1: an erased account loses its queue, not its history. Only what has not left yet
     * goes; a delivery that was sent or given up on is the journal and stays.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            DELETE FROM NotificationDelivery delivery
             WHERE delivery.status = com.fitness.notification.internal.domain.DeliveryStatus.QUEUED
               AND delivery.notification.id IN (
                   SELECT notification.id
                     FROM Notification notification
                    WHERE notification.recipientUserId = :recipientUserId)
            """)
    int deleteQueuedOf(@Param("recipientUserId") UUID recipientUserId);
}
