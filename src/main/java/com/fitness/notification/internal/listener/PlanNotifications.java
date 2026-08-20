package com.fitness.notification.internal.listener;

import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import com.fitness.plan.api.event.PlanAssignedToClient;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/12 §12.1: a client is told when their trainer gives them a new programme.
 *
 * <p>The name comes from the event rather than from a lookup — {@code plan} put it there on purpose,
 * so the email says what was assigned rather than what the programme happens to be called by the
 * time it is read.
 */
@Component
@RequiredArgsConstructor
class PlanNotifications {

    private final NotificationService notifications;
    private final People people;

    @ApplicationModuleListener
    void on(PlanAssignedToClient event) {
        notifications.submit(NotificationRequest
                .to(event.clientUserId(), NotificationType.PLAN_ASSIGNED, event.planId())
                .with(NotificationPayload.PLAN_NAME, event.planName())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.trainerUserId()))
                .build());
    }
}
