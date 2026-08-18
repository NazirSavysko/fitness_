package com.fitness.exercise.api;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseSummary(
        UUID id,
        String name,
        String primaryMuscleGroupName,
        MeasurementType measurementType,
        @Nullable ExerciseCharacter character,
        @Nullable UUID imageMediaId,
        boolean hidden
) {
    public ExerciseSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(primaryMuscleGroupName, "primaryMuscleGroupName");
        Objects.requireNonNull(measurementType, "measurementType");
    }
}
