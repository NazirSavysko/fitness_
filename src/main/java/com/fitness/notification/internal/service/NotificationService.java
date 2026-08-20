package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.ApplicationUrlProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationDelivery;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import com.fitness.notification.internal.repository.NotificationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * The one road from an event to a queued email.
 *
 * <p>Every listener in this module ends here, and this is the whole of the decision it makes:
 *
 * <ol>
 *   <li>can this person be reached at all (docs/52 §10);
 *   <li>do they want this (docs/12 §12.2);
 *   <li>have they already been told (docs/12 §12.4);
 *   <li>when may it go out ({@link DeliverySchedule}).
 * </ol>
 *
 * <p>None of that is business logic. There is no query here into a workout, a plan or a
 * conversation, and no rule that decides a message is due — docs/12 §12.4 puts all of that in the
 * modules that publish the events.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final NotificationDeliveryRepository deliveries;
    private final RecipientResolver recipients;
    private final NotificationSettingsService settings;
    private final DeliverySchedule schedule;
    private final ApplicationUrlProperties urls;
    private final ObjectMapper json;
    private final Clock clock;

    /**
     * Queues one notification, or does nothing at all — which is the normal outcome for somebody
     * who has switched the type off, and for the second arrival of an event that was republished.
     *
     * <p>Runs in a transaction of its own. The listener that called it is already past its own
     * commit (docs/52 §4), so there is nothing left to roll back; what this buys is that one
     * recipient's failure cannot take another's notification with it when an event fans out to two
     * people.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> submit(NotificationRequest request) {
        Optional<Recipient> found =
                recipients.resolve(request.type(), request.recipientUserId(), request.addressOverride());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Recipient recipient = found.get();
        if (!settings.wants(recipient.userId(), request.type())) {
            log.debug("No {} notification for {}: switched off", request.type(), recipient.userId());
            return Optional.empty();
        }

        String key = request.idempotencyKey();
        Optional<Notification> existing = notifications.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            log.debug("Notification {} already exists; the event was seen before", key);
            return Optional.of(existing.get().id());
        }

        Instant now = clock.instant();
        Notification notification = new Notification(
                UUID.randomUUID(),
                recipient.userId(),
                request.type(),
                serialize(withCommonValues(request, recipient)),
                key,
                recipient.language(),
                now);
        try {
            notifications.saveAndFlush(notification);
        } catch (DataIntegrityViolationException collision) {
            // Two copies of the same event, delivered concurrently. The unique index is the real
            // guard; this is only the losing side finding out about it.
            log.debug("Notification {} was written by a concurrent delivery of the same event", key);
            return notifications.findByIdempotencyKey(key).map(Notification::id);
        }

        deliveries.save(new NotificationDelivery(
                UUID.randomUUID(),
                notification,
                Channel.EMAIL,
                schedule.releaseAt(recipient.userId(), request.type(), now)));
        return Optional.of(notification.id());
    }

    /**
     * Adds what every template may use regardless of type: who is being written to, and where the
     * application lives.
     *
     * <p>The address comes from configuration and never from a request header. docs/52 §7 is blunt
     * about why: a forged {@code Host} turns a password-reset link into somebody else's password.
     */
    private Map<String, String> withCommonValues(NotificationRequest request, Recipient recipient) {
        Map<String, String> values = new HashMap<>(request.values());
        values.put(NotificationPayload.RECIPIENT_NAME, recipient.displayName());
        values.put(NotificationPayload.APP_URL, urls.publicUrl());
        return values;
    }

    private String serialize(Map<String, String> values) {
        return json.writeValueAsString(values);
    }
}
