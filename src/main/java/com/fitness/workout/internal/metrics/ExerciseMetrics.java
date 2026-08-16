package com.fitness.workout.internal.metrics;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The computed numbers of one exercise, together with the per-set numbers behind them.
 *
 * @param sets            one entry per submitted set, in the order submitted
 * @param fatigueLastPct  docs/08 §8.4: the fatigue of the last working set — where the person ended
 * @param fatigueAvgPct   the mean over the working sets other than the base one
 */
public record ExerciseMetrics(
        @Nullable BigDecimal tonnageKg,
        @Nullable Integer reps,
        int workingSets,
        @Nullable BigDecimal fatigueLastPct,
        @Nullable BigDecimal fatigueAvgPct,
        List<SetMetrics> sets
) {

    public ExerciseMetrics {
        sets = List.copyOf(sets);
    }
}
