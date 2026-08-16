package com.fitness.coaching.internal.service;

import com.fitness.auth.api.event.AccountBlocked;
import com.fitness.auth.api.event.AccountDeletionRequested;
import com.fitness.auth.api.event.AccountUnblocked;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1 and §21.2. {@code auth} announces what happened to an account and this module
 * decides what that means for a collaboration — {@code auth} knows nothing about trainers.
 *
 * <p>A block suspends rather than ends: a block is often temporary and often a mistake, and cutting
 * a trainer off from a dozen clients irreversibly is too high a price for it (docs/31 item 15).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AccountLifecycleListener {

    private final CoachingService coaching;

    @ApplicationModuleListener
    void on(AccountBlocked event) {
        int suspended = coaching.suspendAllOf(event.accountId());
        if (suspended > 0) {
            log.info("Suspended {} relationship(s) after account {} was blocked",
                    suspended, event.accountId());
        }
    }

    @ApplicationModuleListener
    void on(AccountUnblocked event) {
        int resumed = coaching.resumeAllOf(event.accountId());
        if (resumed > 0) {
            log.info("Resumed {} relationship(s) after account {} was unblocked",
                    resumed, event.accountId());
        }
    }

    @ApplicationModuleListener
    void on(AccountDeletionRequested event) {
        int ended = coaching.terminateAllOf(event.accountId());
        if (ended > 0) {
            log.info("Ended {} relationship(s) after deletion was requested for account {}",
                    ended, event.accountId());
        }
    }
}
