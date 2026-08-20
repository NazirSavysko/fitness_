package com.fitness.notification.internal.service;

import com.fitness.configuration.properties.NotificationProperties;
import com.fitness.notification.internal.domain.Channel;
import com.fitness.notification.internal.domain.DeliveryStatus;
import com.fitness.notification.internal.domain.Notification;
import com.fitness.notification.internal.domain.NotificationDelivery;
import com.fitness.notification.internal.domain.NotificationRules;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import com.fitness.notification.internal.template.RenderedMessage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The queue, doing its one job: take what is due, put it in as few emails as it honestly can, and
 * write down what happened.
 *
 * <p>Grouping is per person, and it splits in two:
 *
 * <ul>
 *   <li>a <strong>security</strong> notification is always its own email — merging a password reset
 *       into a summary called "Your updates" would bury the one message somebody is waiting for;
 *   <li>everything <strong>optional</strong> that is due at the same moment leaves together, which
 *       is what makes the digest of docs/12 §12.2 and the chat window of §12.5 the same mechanism.
 * </ul>
 *
 * <p>Each person is handled in a transaction of their own, so one address that bounces does not
 * roll back the mail to everybody else in the same sweep.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDispatcher {

    private final NotificationDeliveryRepository deliveries;
    private final RecipientResolver recipients;
    private final NotificationRenderer renderer;
    private final EmailRateLimiter rateLimiter;
    private final List<NotificationSender> senders;
    private final NotificationProperties properties;
    private final java.time.Clock clock;

    /** Who has something waiting, and which deliveries it is. Oldest release time first. */
    @Transactional(readOnly = true)
    public Map<UUID, List<UUID>> dueByRecipient() {
        Map<UUID, List<UUID>> grouped = new LinkedHashMap<>();
        deliveries.findDue(
                        DeliveryStatus.QUEUED,
                        clock.instant(),
                        PageRequest.ofSize(properties.queueBatchSize()))
                .forEach(delivery -> grouped
                        .computeIfAbsent(delivery.notification().recipientUserId(), key -> new ArrayList<>())
                        .add(delivery.id()));
        return grouped;
    }

    /**
     * Sends everything currently due for one person.
     *
     * @return how many emails actually left
     */
    @Transactional
    public int dispatchTo(UUID recipientUserId, List<UUID> deliveryIds) {
        Instant now = clock.instant();
        List<NotificationDelivery> due = deliveries.findAllById(deliveryIds).stream()
                .filter(delivery -> delivery.status() == DeliveryStatus.QUEUED)
                .filter(delivery -> !delivery.notBefore().isAfter(now))
                .toList();
        if (due.isEmpty()) {
            return 0;
        }

        List<NotificationDelivery> reachable = new ArrayList<>();
        Recipient recipient = null;
        for (NotificationDelivery delivery : due) {
            Optional<Recipient> resolved = recipients.resolve(
                    delivery.notification().type(), recipientUserId, null);
            if (resolved.isEmpty()) {
                // The account was deleted, or asked to be, between queueing and sending. Recorded
                // rather than dropped: docs/21 §21.1 keeps the journal, and "why did that never
                // arrive?" deserves an answer.
                delivery.markFailed("The recipient is no longer reachable", now);
                deliveries.save(delivery);
                continue;
            }
            recipient = resolved.get();
            reachable.add(delivery);
        }
        if (reachable.isEmpty() || recipient == null) {
            return 0;
        }

        List<List<NotificationDelivery>> emails = group(reachable);
        int sent = 0;
        for (List<NotificationDelivery> email : emails) {
            Optional<Instant> retryAfter = rateLimiter.retryAfter(recipientUserId, now);
            if (retryAfter.isPresent()) {
                log.info("Holding {} notification(s) for {} until {}: hourly limit reached",
                        email.size(), recipientUserId, retryAfter.get());
                email.forEach(delivery -> {
                    delivery.deferUntil(retryAfter.get());
                    deliveries.save(delivery);
                });
                continue;
            }
            if (send(recipient, email, now)) {
                sent++;
            }
        }
        return sent;
    }

    private boolean send(Recipient recipient, List<NotificationDelivery> email, Instant now) {
        List<Notification> covered = email.stream().map(NotificationDelivery::notification).toList();
        RenderedMessage message = covered.size() == 1
                ? renderer.render(covered.getFirst(), recipient)
                : renderer.renderDigest(covered, recipient);
        try {
            senderFor(email.getFirst().channel()).send(recipient, message);
        } catch (RuntimeException failure) {
            log.warn("Delivery to {} failed on attempt {}: {}",
                    recipient.userId(), email.getFirst().attempts() + 1, failure.getMessage());
            email.forEach(delivery -> {
                delivery.markFailed(failure.getMessage() == null ? failure.toString() : failure.getMessage(), now);
                deliveries.save(delivery);
            });
            return false;
        }
        UUID batchId = UUID.randomUUID();
        email.forEach(delivery -> {
            delivery.markSent(batchId, now);
            deliveries.save(delivery);
        });
        return true;
    }

    /**
     * One list per email: every security notification on its own, everything else together.
     */
    private static List<List<NotificationDelivery>> group(List<NotificationDelivery> due) {
        List<List<NotificationDelivery>> emails = new ArrayList<>();
        List<NotificationDelivery> mergeable = new ArrayList<>();
        for (NotificationDelivery delivery : due) {
            if (NotificationRules.isSecurity(delivery.notification().type())) {
                emails.add(List.of(delivery));
            } else {
                mergeable.add(delivery);
            }
        }
        if (!mergeable.isEmpty()) {
            emails.add(List.copyOf(mergeable));
        }
        return emails;
    }

    private NotificationSender senderFor(Channel channel) {
        return senders.stream()
                .filter(sender -> sender.channel() == channel)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No sender for channel " + channel));
    }
}
