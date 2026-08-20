package com.fitness.notification.internal.listener;

import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import com.fitness.workout.api.event.ClientInactive;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/12 §12.1: a trainer is told that a client has not trained for a week.
 *
 * <p>The idempotency key carries the day the sweep found it, which is what stops a daily job from
 * mailing the same trainer every morning about the same silence: one notification per client per
 * day, and the second run of a day that was already swept produces nothing.
 */
@Component
@RequiredArgsConstructor
class WorkoutNotifications {

    private final NotificationService notifications;
    private final People people;

    @ApplicationModuleListener
    void on(ClientInactive event) {
        notifications.submit(NotificationRequest
                .to(event.trainerUserId(),
                        NotificationType.CLIENT_INACTIVE,
                        event.clientUserId() + "@" + event.detectedOn())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.clientUserId()))
                .with(NotificationPayload.LAST_WORKOUT_ON, Dates.dayOrDash(event.lastWorkoutAt()))
                .build());
    }
}
