package com.fitness.notification.internal.listener;

import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.event.MediaExpiringSoon;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/11 §11.3: seven days' warning before a video reaches the end of its storage period.
 *
 * <p>Only videos. The event covers every kind of file {@code media} holds, and docs/12 §12.1 has a
 * row for a video being deleted and none for a profile photograph — which never expires anyway.
 */
@Component
@RequiredArgsConstructor
class MediaNotifications {

    private final NotificationService notifications;

    @ApplicationModuleListener
    void on(MediaExpiringSoon event) {
        if (event.purpose() != MediaPurpose.WORKOUT_VIDEO) {
            return;
        }
        notifications.submit(NotificationRequest
                .to(event.ownerUserId(), NotificationType.VIDEO_EXPIRING, event.mediaFileId())
                .with(NotificationPayload.EXPIRES_ON, Dates.day(event.expiresAt()))
                .build());
    }
}
