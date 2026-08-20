package com.fitness.notification.internal.listener;

import com.fitness.exercise.api.event.ExerciseSubmissionReviewed;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The author of a proposed exercise hears what an administrator decided (docs/13 §13.1).
 *
 * <p>Not one of the fourteen rows of docs/12 §12.1 — that table predates the submission review of
 * docs/04 §4.6, and a review nobody is told about is a review that reaches the person who proposed
 * it only if they think to look. Optional, like everything that is not about security.
 */
@Component
@RequiredArgsConstructor
class CatalogueNotifications {

    private final NotificationService notifications;

    @ApplicationModuleListener
    void on(ExerciseSubmissionReviewed event) {
        notifications.submit(NotificationRequest
                .to(event.authorUserId(),
                        NotificationType.EXERCISE_SUBMISSION_REVIEWED,
                        event.submissionId())
                .with(NotificationPayload.OUTCOME, event.outcome().toLowerCase(Locale.ROOT))
                .with(NotificationPayload.REASON, "")
                .build());
    }
}
