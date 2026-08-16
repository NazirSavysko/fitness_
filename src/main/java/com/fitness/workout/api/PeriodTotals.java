package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What a person did over a period (docs/08 §8.7). Null means "nothing applicable", never zero. */
public record PeriodTotals(
        LocalDate from,
        LocalDate to,
        int sessions,
        @Nullable BigDecimal totalTonnageKg,
        @Nullable Integer totalReps,
        @Nullable Integer totalSets,
        @Nullable Integer totalDurationSec,
        @Nullable BigDecimal fatigueIndex
) {

    public PeriodTotals {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }
}
