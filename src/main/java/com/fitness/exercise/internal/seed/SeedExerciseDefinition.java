package com.fitness.exercise.internal.seed;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Builder
@Getter
final class SeedExerciseDefinition {

    private final int rowNumber;
    private final String externalId;
    private final String name;
    private final @Nullable String description;
    private final @Nullable String commonMistakes;
    private final String primaryMuscleCode;
    @Builder.Default
    private final List<String> secondaryMuscleCodes = List.of();
    @Builder.Default
    private final List<String> equipmentCodes = List.of();
    private final MeasurementType measurementType;
    private final @Nullable ExerciseCharacter character;
    private final @Nullable MovementType movementType;
    private final @Nullable Difficulty difficulty;
    private final @Nullable Laterality laterality;
    private final @Nullable String imageReference;
}
