package com.fitness.workout.internal.service;

import com.fitness.workout.internal.domain.WorkoutLimits;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * The start time comes from the client and may genuinely be hours old — the session happened
 * offline. It may not be in the future, and a week is well past anything a phone would still be
 * holding unsent.
 */
final class SessionStartTimes {

    /** A little slack for a phone whose clock runs fast. */
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private SessionStartTimes() {
    }

    static Optional<IngestionOutcome.Rejected> validate(Instant startedAt, Instant now) {
        if (startedAt.isAfter(now.plus(CLOCK_SKEW))) {
            return Optional.of(IngestionOutcome.Rejected.of(
                    IngestionOutcome.Reason.START_IN_FUTURE,
                    "A session cannot have started in the future"));
        }
        if (startedAt.isBefore(now.minus(WorkoutLimits.MAX_START_BACKDATE))) {
            return Optional.of(IngestionOutcome.Rejected.of(
                    IngestionOutcome.Reason.START_TOO_OLD,
                    "A session older than " + WorkoutLimits.MAX_START_BACKDATE.toDays()
                            + " days can no longer be submitted"));
        }
        return Optional.empty();
    }
}
