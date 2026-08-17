package com.fitness.workout.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.workout.internal.repository.WorkoutStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1: {@code workout} removes the sessions, sets, steps and personal records of an erased
 * account, and nothing belonging to anybody else.
 *
 * <p>This is the largest volume of data any module deletes for one person — two years of training is
 * tens of thousands of step rows — and it is also the most consequential, because it is the one thing
 * the product exists to keep. It happens only in response to {@code AccountDeleted}, which arrives
 * thirty days after the request, never on the request itself.
 *
 * <p>Idempotent: a second delivery of the same event finds nothing left to remove.
 */
@Slf4j
@Component("workoutAccountDeletedListener")
@RequiredArgsConstructor
class AccountDeletedListener {

    private final WorkoutStore store;

    @ApplicationModuleListener
    void on(AccountDeleted event) {
        int removed = store.deleteAllOfUser(event.userId());
        if (removed > 0) {
            log.info("Removed {} session(s) and all personal records of erased account {}",
                    removed, event.userId());
        }
    }
}
