package com.fitness.exercise.web.dto;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseCard(
        UUID id,
        String name,
        @Nullable String description,
        @Nullable String commonMistakes,
        MuscleGroupResponse primaryMuscleGroup,
        List<MuscleGroupResponse> secondaryMuscles,
        List<EquipmentResponse> equipment,
        MeasurementType measurementType,
        @Nullable ExerciseCharacter character,
        @Nullable MovementType movementType,
        @Nullable Difficulty difficulty,
        @Nullable Laterality laterality,
        @Nullable UUID imageMediaId,
        List<VideoLinkResponse> videos,
        List<AlternativeExerciseResponse> alternatives,
        boolean personal,
        boolean ownedByCurrentUser,
        boolean hidden,
        boolean favorite,
        /** The exercise outlived the account that created it and is kept read-only (docs/21 §21.1). */
        boolean authorDeleted,
        long version
) {

    public ExerciseCard {
        secondaryMuscles = List.copyOf(secondaryMuscles);
        equipment = List.copyOf(equipment);
        videos = List.copyOf(videos);
        alternatives = List.copyOf(alternatives);
    }
}
