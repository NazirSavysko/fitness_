package com.fitness.exercise.internal.service;

import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseCardView(
        UUID id,
        String name,
        @Nullable String description,
        @Nullable String commonMistakes,
        ReferenceView primaryMuscleGroup,
        List<ReferenceView> secondaryMuscles,
        List<ReferenceView> equipment,
        MeasurementType measurementType,
        @Nullable MovementType movementType,
        @Nullable ExerciseCharacter character,
        @Nullable Difficulty difficulty,
        @Nullable Laterality laterality,
        @Nullable UUID imageMediaId,
        List<VideoView> videos,
        List<ExerciseSummary> alternatives,
        boolean favourite,
        boolean custom,
        boolean ownedByCurrentUser,
        boolean hidden,
        /** docs/21 §21.1: the author's account was erased and this exercise was kept because it is used. */
        boolean authorDeleted,
        long version
) {
}
