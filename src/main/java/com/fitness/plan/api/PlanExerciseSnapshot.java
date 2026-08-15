package com.fitness.plan.api;

import com.fitness.exercise.api.MeasurementType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One exercise inside a block, with the catalogue name and measurement type already resolved so
 * that a caller never has to reach into the catalogue while rendering or freezing a session.
 */
public record PlanExerciseSnapshot(
        UUID planExerciseId,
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
        int restSec,
        boolean lastSetToFailure,
        @Nullable String note,
        List<UUID> alternativeExerciseIds,
        List<PlanSetSnapshot> sets
) {

    public PlanExerciseSnapshot {
        Objects.requireNonNull(planExerciseId, "planExerciseId");
        Objects.requireNonNull(exerciseId, "exerciseId");
        Objects.requireNonNull(exerciseName, "exerciseName");
        Objects.requireNonNull(measurementType, "measurementType");
        alternativeExerciseIds = List.copyOf(alternativeExerciseIds);
        sets = List.copyOf(sets);
    }
}
