package com.fitness.workout.api.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * docs/21 §21.7: a trainer is told that one of their clients has not trained for a week.
 *
 * <p>Published by {@code workout} rather than {@code coaching}, which is where the first version of
 * the documentation put it. {@code coaching} sits at level 3 and cannot reach {@code workout} at
 * level 7, so it has no way of knowing when anybody last trained; the rule as written could not be
 * implemented. The sweep runs here and asks {@code coaching} for the live pairs instead, which is a
 * permitted direction.
 *
 * @param lastWorkoutAt when they last trained, or {@code null} if they never have
 * @param detectedOn    the day the sweep ran, so a daily job produces one notification per client
 *                      per day rather than one every morning for the same silence
 */
public record ClientInactive(
        UUID eventId,
        UUID trainerUserId,
        UUID clientUserId,
        @Nullable Instant lastWorkoutAt,
        LocalDate detectedOn,
        Instant occurredAt) {

    public ClientInactive {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(trainerUserId, "trainerUserId");
        Objects.requireNonNull(clientUserId, "clientUserId");
        Objects.requireNonNull(detectedOn, "detectedOn");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
