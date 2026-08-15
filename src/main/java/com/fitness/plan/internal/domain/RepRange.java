package com.fitness.plan.internal.domain;

import org.jspecify.annotations.Nullable;

/** docs/05 §5.6: a number or a range, {@code 10} or {@code 8-12}. */
public record RepRange(int min, int max) {

    public RepRange {
        if (min < PlanLimits.MIN_REPS || max > PlanLimits.MAX_REPS) {
            throw new IllegalArgumentException(
                    "Repetitions must be between " + PlanLimits.MIN_REPS + " and " + PlanLimits.MAX_REPS);
        }
        if (min > max) {
            throw new IllegalArgumentException("The lower bound of a repetition range cannot exceed the upper one");
        }
    }

    public static RepRange exactly(int reps) {
        return new RepRange(reps, reps);
    }

    public static @Nullable RepRange of(@Nullable Integer min, @Nullable Integer max) {
        if (min == null && max == null) {
            return null;
        }
        if (min == null || max == null) {
            throw new IllegalArgumentException("A repetition range needs both bounds or neither");
        }
        return new RepRange(min, max);
    }

    public boolean isExact() {
        return min == max;
    }
}
