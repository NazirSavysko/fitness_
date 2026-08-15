package com.fitness.workout.internal.service;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What happened to a submitted session.
 *
 * <p>The service returns a type rather than a status code, and the controller decides how each case
 * looks on the wire. {@link AlreadyRecorded} is the one that matters: a person in a tunnel pressing
 * "save" five times gets one session, and the fifth answer says so plainly instead of pretending a
 * fifth write happened.
 *
 * <p>Each variant carries a finished view rather than an entity, so nothing has to be read after
 * the transaction that produced it has closed.
 */
public sealed interface IngestionOutcome {

    record Created(WorkoutViews.Session session) implements IngestionOutcome {
    }

    record Updated(WorkoutViews.Session session) implements IngestionOutcome {
    }

    /** The session is over. Its stored version is returned and nothing was modified. */
    record AlreadyRecorded(WorkoutViews.Session session, boolean submissionDiffered)
            implements IngestionOutcome {
    }

    record Rejected(Reason reason, String detail, @Nullable UUID conflictingSessionId)
            implements IngestionOutcome {

        public static Rejected of(Reason reason, String detail) {
            return new Rejected(reason, detail, null);
        }
    }

    enum Reason {
        /**
         * The identifier belongs to somebody else. Reported as "not found" so that a stranger
         * cannot learn which session identifiers exist.
         */
        NOT_YOURS,
        START_IN_FUTURE,
        START_TOO_OLD,
        ANOTHER_SESSION_IN_PROGRESS,
        PLAN_DAY_UNAVAILABLE
    }
}
