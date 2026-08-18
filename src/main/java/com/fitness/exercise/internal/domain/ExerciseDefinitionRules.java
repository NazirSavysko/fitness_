package com.fitness.exercise.internal.domain;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.MeasurementType;
import java.util.Collection;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class ExerciseDefinitionRules {

    private ExerciseDefinitionRules() {
    }

    public static void validate(
            MeasurementType measurementType,
            @Nullable ExerciseCharacter character,
            @Nullable MovementType movementType,
            @Nullable Laterality laterality,
            Collection<String> equipmentCodes
    ) {
        Objects.requireNonNull(measurementType, "measurementType");
        Objects.requireNonNull(equipmentCodes, "equipmentCodes");

        if (measurementType == MeasurementType.REPS_ONLY
                && equipmentCodes.stream().anyMatch(ExerciseDefinitionRules::isExternalWeight)) {
            throw new IllegalArgumentException("Weighted equipment is incompatible with REPS_ONLY");
        }
        if (measurementType == MeasurementType.DISTANCE_TIME && character == ExerciseCharacter.ISOLATION) {
            throw new IllegalArgumentException("DISTANCE_TIME is incompatible with ISOLATION");
        }
        if (laterality == Laterality.UNILATERAL && movementType == MovementType.CARDIO) {
            throw new IllegalArgumentException("UNILATERAL is incompatible with CARDIO");
        }
    }

    private static boolean isExternalWeight(String code) {
        return "BARBELL".equals(code) || "DUMBBELL".equals(code);
    }
}
