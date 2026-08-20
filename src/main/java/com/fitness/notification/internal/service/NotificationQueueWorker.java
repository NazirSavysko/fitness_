package com.fitness.notification.internal.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The minute sweep of docs/21 §21.6.
 *
 * <p>Deliberately thin: it holds no transaction of its own, so the failure of one person's email
 * cannot roll back another's, and it catches everything, because a scheduled method that throws is
 * a scheduled method that has run for the last time in some configurations.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationQueueWorker {

    private final NotificationDispatcher dispatcher;

    @Scheduled(cron = "0 * * * * *")
    public void drainQueue() {
        Map<UUID, List<UUID>> due;
        try {
            due = dispatcher.dueByRecipient();
        } catch (RuntimeException failure) {
            log.error("The notification queue could not be read", failure);
            return;
        }
        if (due.isEmpty()) {
            return;
        }
        int sent = 0;
        for (Map.Entry<UUID, List<UUID>> recipient : due.entrySet()) {
            try {
                sent += dispatcher.dispatchTo(recipient.getKey(), recipient.getValue());
            } catch (RuntimeException failure) {
                log.error("Notifications for {} could not be dispatched", recipient.getKey(), failure);
            }
        }
        log.info("Notification queue: {} email(s) sent for {} recipient(s)", sent, due.size());
    }
}
