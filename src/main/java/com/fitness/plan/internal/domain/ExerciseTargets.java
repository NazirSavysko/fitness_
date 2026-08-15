package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The planned parameters of one exercise inside a block (docs/05 §5.6). In simple mode this is the
 * whole plan for that exercise; in detailed mode it still holds, and the per-set rows refine it.
 */
public record ExerciseTargets(
        @Nullable RepRange reps,
        @Nullable BigDecimal weightKg,
        @Nullable BigDecimal percentOfOneRepMax,
        @Nullable Integer durationSec,
        @Nullable BigDecimal distanceM,
        @Nullable Tempo tempo,
        @Nullable Integer restSec,
        boolean lastSetToFailure,
        SetTechnique plannedTechnique,
        @Nullable String note
) {

    public ExerciseTargets {
        Objects.requireNonNull(plannedTechnique, "plannedTechnique");
        weightKg = Ranges.inRange(weightKg, PlanLimits.MIN_WEIGHT_KG, PlanLimits.MAX_WEIGHT_KG, "weightKg");
        percentOfOneRepMax = Ranges.inRange(
                percentOfOneRepMax, PlanLimits.MIN_PERCENT_1RM, PlanLimits.MAX_PERCENT_1RM, "percentOfOneRepMax");
        distanceM = Ranges.inRange(distanceM, PlanLimits.MIN_DISTANCE_M, PlanLimits.MAX_DISTANCE_M, "distanceM");
        durationSec = Ranges.inRange(
                durationSec, PlanLimits.MIN_DURATION_SEC, PlanLimits.MAX_DURATION_SEC, "durationSec");
        restSec = Ranges.inRange(restSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restSec");
        note = PlanText.optional(note, PlanLimits.MAX_NOTE_LENGTH, "note");
    }

    /** docs/05 §5.8: what a freshly added exercise starts with. */
    public static ExerciseTargets defaults(MeasurementType measurementType) {
        RepRange reps = switch (measurementType) {
            case WEIGHT_REPS, REPS_ONLY -> RepRange.exactly(PlanLimits.DEFAULT_REPS);
            case TIME, DISTANCE_TIME -> null;
        };
        Integer duration = switch (measurementType) {
            case WEIGHT_REPS, REPS_ONLY -> null;
            case TIME, DISTANCE_TIME -> 60;
        };
        return new ExerciseTargets(
                reps, null, null, duration, null, null, null, false, SetTechnique.NORMAL, null);
    }

    public void requireCompatibleWith(MeasurementType measurementType) {
        List<String> violations = MeasurementTargets.violations(
                measurementType,
                reps != null,
                weightKg != null,
                percentOfOneRepMax != null,
                durationSec != null,
                distanceM != null);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(
                    "Targets " + violations + " do not match measurement type " + measurementType);
        }
    }
}
