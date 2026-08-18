package com.fitness.media.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1, the row of the table that belongs to this module: every file of that owner goes,
 * objects included. There is nothing to keep — unlike a message or a comment, a file has no meaning
 * to anybody else once its owner is gone.
 *
 * <p>It reacts to {@code AccountDeleted} rather than {@code AccountDeletionRequested}. The request
 * opens a thirty-day window in which the person can come back, and deleting their videos on day one
 * would make coming back pointless.
 *
 * <p>There is deliberately no listener for {@code CoachingRelationEnded}. Deleting on relationship
 * end is the intuitive wrong answer — docs/21 §21.3 leaves the client's videos alone until retention
 * expires — and a listener for it would also mean this module depending on {@code coaching}, which
 * docs/11 §11.5 forbids outright.
 */
@Slf4j
// Named explicitly: coaching declares a class with the same simple name, and two beans colliding
// on name once stopped this application from starting (docs/31 decision 60).
@Component("mediaAccountLifecycleListener")
@RequiredArgsConstructor
class AccountLifecycleListener {

    private final MediaRetentionService retention;

    @ApplicationModuleListener
    void on(AccountDeleted event) {
        int removed = retention.deleteEverythingOwnedBy(event.userId());
        log.info("Removed {} file(s) belonging to deleted account {}", removed, event.userId());
    }
}
