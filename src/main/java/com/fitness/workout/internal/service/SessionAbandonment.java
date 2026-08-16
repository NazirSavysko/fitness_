package com.fitness.workout.internal.service;

import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Closing one abandoned session, in its own transaction and under a row lock.
 *
 * <p>Separate from the job so that each session commits on its own: one that cannot be closed must
 * not take the rest of the batch down with it, and the lock makes the operation safe to run while
 * the owner is submitting the very same session.
 */
@Component
@RequiredArgsConstructor
class SessionAbandonment {

    private final WorkoutStore store;
    private final PersonalRecordService personalRecords;
    private final Clock clock;

    /**
     * @return whether this call was the one that closed it. A session already finished by its
     *         owner, or already closed by an earlier run, counts as nothing done — which is what
     *         makes the job idempotent.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    boolean close(UUID sessionId) {
        WorkoutSession session = store.findForUpdate(sessionId).orElse(null);
        Instant now = clock.instant();
        if (session == null || !session.abandonedBy(now)) {
            return false;
        }
        session.abandon(now);
        // docs/08 §8.5: an abandoned session keeps its sets and takes part in the metrics, so the
        // records it produced count exactly as they would on a normal finish.
        personalRecords.applyFrom(session);
        store.flush();
        return true;
    }
}
