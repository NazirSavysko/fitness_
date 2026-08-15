package com.fitness.plan.api;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * One step of a planned set. Weight and repetitions live here and nowhere else
 * (docs/06 §6.5, docs/31 item 19).
 *
 * <p>Repetitions are a range because simple mode plans a range ("8-10"); a step that came from
 * detailed mode reports the same number as both bounds.
 */
public record PlanStepSnapshot(
        int orderIndex,
        @Nullable BigDecimal weightKg,
        @Nullable Integer repsMin,
        @Nullable Integer repsMax,
        @Nullable Integer durationSec,
        @Nullable BigDecimal distanceM
) {
}
