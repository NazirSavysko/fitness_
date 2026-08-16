package com.fitness.workout.internal.metrics;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * The computed numbers of one set. Every field is nullable and {@code null} always means "does not
 * apply here" — never zero. A plank has no tonnage; a lift of zero kilograms has a tonnage of zero.
 * A chart has to be able to tell those apart.
 */
public record SetMetrics(
        @Nullable BigDecimal tonnageKg,
        @Nullable Integer totalReps,
        @Nullable BigDecimal estimatedStrength,
        @Nullable BigDecimal fatiguePct
) {

    static SetMetrics none() {
        return new SetMetrics(null, null, null, null);
    }
}
