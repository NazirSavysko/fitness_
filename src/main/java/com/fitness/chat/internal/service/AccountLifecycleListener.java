package com.fitness.chat.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1, the row of the table that belongs to this module: delete that person's messages and
 * attachments, and leave a "user deleted" marker in the conversation.
 *
 * <p>It reacts to {@code AccountDeleted} rather than {@code AccountDeletionRequested}. The request
 * starts a thirty-day window in which the person can still come back; erasing their side of every
 * conversation on day one would make coming back meaningless.
 */
@Slf4j
// Named explicitly: coaching and media declare classes with the same simple name, and two beans
// colliding on name once stopped this application from starting (docs/31 decision 60).
@Component("chatAccountLifecycleListener")
@RequiredArgsConstructor
class AccountLifecycleListener {

    private final MessageErasureService erasure;

    @ApplicationModuleListener
    void on(AccountDeleted event) {
        int erased = erasure.erase(event.userId());
        log.info("Erased {} message(s) of deleted account {} and left the conversation marker",
                erased, event.userId());
    }
}
