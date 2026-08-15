package com.fitness.plan.internal.service;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One exercise of the builder tree. {@code sets} always holds the effective list — simple mode
 * expanded — and {@code detailedMode} tells the builder which editor to show for it.
 */
public record PlanExerciseView(
        UUID id,
        UUID exerciseId,
        String exerciseName,
        MeasurementType measurementType,
        int orderIndex,
        @Nullable Integer targetRepsMin,
        @Nullable Integer targetRepsMax,
        @Nullable BigDecimal targetWeightKg,
        @Nullable BigDecimal targetPercentOfOneRepMax,
        @Nullable Integer targetDurationSec,
        @Nullable BigDecimal targetDistanceM,
        @Nullable String tempo,
        @Nullable Integer restSec,
        int effectiveRestSec,
        boolean lastSetToFailure,
        SetTechnique plannedTechnique,
        @Nullable String note,
        boolean detailedMode,
        List<UUID> alternativeExerciseIds,
        List<PlanSetSnapshot> sets
) {

    public PlanExerciseView {
        alternativeExerciseIds = List.copyOf(alternativeExerciseIds);
        sets = List.copyOf(sets);
    }
}
