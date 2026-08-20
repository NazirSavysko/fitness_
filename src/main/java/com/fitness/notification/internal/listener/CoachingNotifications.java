package com.fitness.notification.internal.listener;

import com.fitness.coaching.api.event.CoachingRelationDeclined;
import com.fitness.coaching.api.event.CoachingRelationEnded;
import com.fitness.coaching.api.event.CoachingRelationEstablished;
import com.fitness.coaching.api.event.CoachingRelationRequested;
import com.fitness.coaching.api.event.CoachingRelationSuspended;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Everything that happens to a collaboration, from the module that has never heard of email
 * (docs/20 §20.2: {@code coaching} publishes, it does not notify).
 *
 * <p>Both sides are told when a collaboration starts and when it ends, which is what docs/21 §21.3
 * and §21.4 ask for. That is two notifications from one event, each with its own idempotency key —
 * one for each person, so switching the type off silences one of them and not the other.
 */
@Component
@RequiredArgsConstructor
class CoachingNotifications {

    private final NotificationService notifications;
    private final People people;

    @ApplicationModuleListener
    void on(CoachingRelationRequested event) {
        notifications.submit(NotificationRequest
                .to(event.recipientId(), NotificationType.COACHING_REQUEST_RECEIVED, event.relationId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.senderId()))
                .with(NotificationPayload.MESSAGE, event.message())
                .build());
    }

    @ApplicationModuleListener
    void on(CoachingRelationEstablished event) {
        tellBoth(NotificationType.COACHING_REQUEST_ACCEPTED, event.relationId(),
                event.trainerUserId(), event.clientUserId());
    }

    /**
     * Told to both parties, because the event does not say which of them was waiting for an answer.
     * A declined request, a cancelled one and an expired one all end the same conversation, and both
     * people have a stake in knowing it is over.
     */
    @ApplicationModuleListener
    void on(CoachingRelationDeclined event) {
        String outcome = event.outcome().name().toLowerCase(Locale.ROOT);
        notifications.submit(NotificationRequest
                .to(event.trainerUserId(), NotificationType.COACHING_REQUEST_DECLINED, event.relationId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.clientUserId()))
                .with(NotificationPayload.OUTCOME, outcome)
                .build());
        notifications.submit(NotificationRequest
                .to(event.clientUserId(), NotificationType.COACHING_REQUEST_DECLINED, event.relationId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.trainerUserId()))
                .with(NotificationPayload.OUTCOME, outcome)
                .build());
    }

    @ApplicationModuleListener
    void on(CoachingRelationEnded event) {
        tellBoth(NotificationType.COACHING_ENDED, event.relationId(),
                event.trainerUserId(), event.clientUserId());
    }

    /**
     * docs/21 §21.2 item 4: when a <em>trainer</em> is blocked their clients are told, because for
     * the duration they manage their own programmes again. There is no notification the other way
     * round — docs/12 §12.1 has no row for it, and a blocked client is not reading their email
     * about themselves.
     */
    @ApplicationModuleListener
    void on(CoachingRelationSuspended event) {
        if (!event.suspendedUserId().equals(event.trainerUserId())) {
            return;
        }
        notifications.submit(NotificationRequest
                .to(event.clientUserId(), NotificationType.TRAINER_UNAVAILABLE, event.eventId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.trainerUserId()))
                .build());
    }

    private void tellBoth(NotificationType type, UUID relationId, UUID trainerId, UUID clientId) {
        notifications.submit(NotificationRequest.to(trainerId, type, relationId)
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(clientId))
                .build());
        notifications.submit(NotificationRequest.to(clientId, type, relationId)
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(trainerId))
                .build());
    }
}
