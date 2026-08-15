package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** One step of a planned set as the client submits it. Weight and repetitions live only here. */
public record PlannedStep(
        @Nullable BigDecimal weightKg,
        @Nullable Integer reps,
        @Nullable Integer durationSec,
        @Nullable BigDecimal distanceM
) {

    public PlannedStep {
        weightKg = Ranges.inRange(weightKg, PlanLimits.MIN_WEIGHT_KG, PlanLimits.MAX_WEIGHT_KG, "weightKg");
        reps = Ranges.inRange(reps, PlanLimits.MIN_REPS, PlanLimits.MAX_REPS, "reps");
        durationSec = Ranges.inRange(
                durationSec, PlanLimits.MIN_DURATION_SEC, PlanLimits.MAX_DURATION_SEC, "durationSec");
        distanceM = Ranges.inRange(distanceM, PlanLimits.MIN_DISTANCE_M, PlanLimits.MAX_DISTANCE_M, "distanceM");
    }

    public void requireCompatibleWith(MeasurementType measurementType) {
        List<String> violations = MeasurementTargets.violations(
                measurementType, reps != null, weightKg != null, false, durationSec != null, distanceM != null);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(
                    "Step values " + violations + " do not match measurement type " + measurementType);
        }
    }
}
