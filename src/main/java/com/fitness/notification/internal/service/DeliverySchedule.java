package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.NotificationRules;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * When a notification is allowed to leave.
 *
 * <p>Three waits, one column. docs/12 gives them separately and they are the same mechanism: a
 * delivery is written with a release time and the queue does not look at it before then.
 *
 * <ul>
 *   <li><strong>Digest</strong> (§12.2) — the person asked for one email instead of many, so
 *       everything optional waits for the next summary. A verification link never does: a
 *       preference about volume must not become a preference about being locked out.
 *   <li><strong>Chat</strong> (§12.5) — at most one email about messages every fifteen minutes.
 *       A second message inside the window joins the email already queued rather than starting a
 *       window of its own, which is what stops a conversation from ratcheting the wait forwards.
 *   <li><strong>Everything else</strong> — now.
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class DeliverySchedule {

    private static final List<NotificationType> MESSAGES = List.of(NotificationType.MESSAGE_RECEIVED);

    private final NotificationDeliveryRepository deliveries;
    private final NotificationSettingsService settings;
    private final NotificationProperties properties;

    public Instant releaseAt(UUID recipientUserId, NotificationType type, Instant now) {
        if (NotificationRules.mayBeDigested(type) && settings.digestMode(recipientUserId)) {
            return digestRelease(recipientUserId, now);
        }
        Duration window = NotificationRules.batchWindow(type);
        if (window.isZero()) {
            return now;
        }
        return batchRelease(recipientUserId, now, window);
    }

    private Instant digestRelease(UUID recipientUserId, Instant now) {
        Set<NotificationType> digestable = NotificationRules.optionalTypes();
        Instant pending = deliveries.earliestQueuedFor(recipientUserId, digestable);
        if (pending != null) {
            return pending;
        }
        return now.plus(properties.digestInterval());
    }

    private Instant batchRelease(UUID recipientUserId, Instant now, Duration window) {
        Instant pending = deliveries.earliestQueuedFor(recipientUserId, MESSAGES);
        if (pending != null) {
            return pending;
        }
        @Nullable Instant previousEmail = deliveries.latestReleasedFor(recipientUserId, MESSAGES);
        if (previousEmail == null) {
            return now;
        }
        Instant next = previousEmail.plus(window);
        return next.isAfter(now) ? next : now;
    }
}
