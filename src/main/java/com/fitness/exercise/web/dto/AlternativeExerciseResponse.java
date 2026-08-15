package com.fitness.exercise.web.dto;

import com.fitness.exercise.api.MeasurementType;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record AlternativeExerciseResponse(
        UUID id,
        String name,
        String primaryMuscleGroupName,
        MeasurementType measurementType,
        @Nullable UUID imageMediaId,
        boolean hidden
) {
}
