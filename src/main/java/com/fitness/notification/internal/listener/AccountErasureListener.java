package com.fitness.notification.internal.listener;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.notification.internal.repository.NotificationDeliveryRepository;
import com.fitness.notification.internal.service.NotificationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * docs/21 §21.1, the row of the table that belongs to this module: <strong>settings and queue go,
 * history stays.</strong>
 *
 * <p>The distinction is the whole point. Somebody's preferences are their data and leave with them;
 * anything still queued is about to be sent to an address that no longer belongs to anybody and must
 * not go. What was already sent is a journal — "was that person ever told they were blocked?" is a
 * question that has to survive them closing the account.
 */
@Slf4j
@Component("notificationAccountErasureListener")
@RequiredArgsConstructor
class AccountErasureListener {

    private final NotificationSettingsService settings;
    private final NotificationDeliveryRepository deliveries;

    @ApplicationModuleListener
    @Transactional
    public void on(AccountDeleted event) {
        int cancelled = deliveries.deleteQueuedOf(event.userId());
        int forgotten = settings.forget(event.userId());
        log.info("Erased {} notification setting(s) and cancelled {} queued delivery(ies) for {};"
                        + " the delivery history was kept",
                forgotten, cancelled, event.userId());
    }
}
