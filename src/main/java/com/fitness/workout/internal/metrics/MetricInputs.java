package com.fitness.workout.internal.metrics;

import com.fitness.plan.api.SetPurpose;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the calculator needs to know, and nothing else. No entity, no identifier, no timestamp —
 * just the numbers, so the same inputs can be written down in a JSON file and replayed by two
 * codebases.
 */
public final class MetricInputs {

    private MetricInputs() {
    }

    public record Step(
            @Nullable BigDecimal weightKg,
            @Nullable Integer reps,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }

    public record Set(SetPurpose purpose, List<Step> steps) {

        public Set {
            Objects.requireNonNull(purpose, "purpose");
            steps = List.copyOf(steps);
        }

        public boolean working() {
            return purpose == SetPurpose.WORKING;
        }

        /** A set copied from the plan but never performed carries no steps and counts for nothing. */
        public boolean performed() {
            return !steps.isEmpty();
        }

        /**
         * docs/08 §8.4: for a multi-step set every strength calculation uses the first step alone.
         * The later steps of a dropset happen past failure with deliberately reduced weight;
         * counting them would report a collapse where none happened.
         */
        public @Nullable Step openingStep() {
            return steps.isEmpty() ? null : steps.getFirst();
        }
    }
}
