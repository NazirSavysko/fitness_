package com.fitness.notification.internal.listener;

import com.fitness.chat.api.event.MessageSent;
import com.fitness.chat.api.event.VideoCommented;
import com.fitness.chat.api.event.WorkoutCommented;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Messages and the trainer's comments (docs/12 §12.1).
 *
 * <p><strong>No excerpt of anything anybody wrote appears in an email.</strong> The message says
 * that there is a message and links to it. Email is forwarded, printed and left open on screens, and
 * a private conversation between a client and their trainer belongs in the application.
 *
 * <p>Chat is also the one type with a window on it: docs/12 §12.5 allows one email about new
 * messages every fifteen minutes, and everything that arrives inside the window leaves in the same
 * one. Nothing here implements that — the notification is queued with a release time and
 * {@code DeliverySchedule} decides it.
 */
@Component
@RequiredArgsConstructor
class ChatNotifications {

    private final NotificationService notifications;
    private final People people;

    @ApplicationModuleListener
    void on(MessageSent event) {
        notifications.submit(NotificationRequest
                .to(event.recipientUserId(), NotificationType.MESSAGE_RECEIVED, event.messageId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.senderUserId()))
                .build());
    }

    @ApplicationModuleListener
    void on(WorkoutCommented event) {
        notifications.submit(NotificationRequest
                .to(event.clientUserId(), NotificationType.WORKOUT_COMMENTED, event.commentId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.trainerUserId()))
                .build());
    }

    @ApplicationModuleListener
    void on(VideoCommented event) {
        notifications.submit(NotificationRequest
                .to(event.clientUserId(), NotificationType.VIDEO_COMMENTED, event.commentId())
                .with(NotificationPayload.OTHER_PARTY_NAME, people.nameOf(event.trainerUserId()))
                .build());
    }
}
