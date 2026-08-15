package com.fitness.exercise.internal.service;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record CreateExerciseCommand(
        String baseLanguage,
        String name,
        @Nullable String description,
        @Nullable String commonMistakes,
        UUID primaryMuscleGroupId,
        Set<UUID> secondaryMuscleGroupIds,
        Set<UUID> equipmentIds,
        MeasurementType measurementType,
        @Nullable MovementType movementType,
        @Nullable ExerciseCharacter character,
        @Nullable Difficulty difficulty,
        @Nullable Laterality laterality,
        @Nullable UUID imageMediaId,
        List<VideoCommand> videos,
        List<UUID> alternativeExerciseIds
) {
}
