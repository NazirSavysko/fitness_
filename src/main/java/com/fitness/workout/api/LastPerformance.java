package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What this person did with this exercise the last time they trained it.
 *
 * <p>docs/07 §7.1 calls this the single most useful element of the workout screen and the reason
 * people keep a training diary at all, so it carries every working set of that session rather than
 * one aggregate — the screen shows a previous result beside each set.
 */
public record LastPerformance(
        UUID exerciseId,
        UUID workoutId,
        Instant performedAt,
        List<PerformedSet> sets
) {

    public LastPerformance {
        Objects.requireNonNull(exerciseId, "exerciseId");
        Objects.requireNonNull(workoutId, "workoutId");
        Objects.requireNonNull(performedAt, "performedAt");
        sets = List.copyOf(sets);
    }

    /** The opening step of one working set — the part a person compares themselves against. */
    public record PerformedSet(
            int setNumber,
            @Nullable BigDecimal weightKg,
            @Nullable Integer reps,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }
}
