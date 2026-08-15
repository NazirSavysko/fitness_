package com.fitness.exercise.internal.seed;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/** A validated, provider-neutral catalogue row ready for an idempotent write. */
@Getter
public final class SeedExerciseCommand {

    private final String externalId;
    private final String name;
    private final @Nullable String description;
    private final @Nullable String commonMistakes;
    private final String primaryMuscleCode;
    private final List<String> secondaryMuscleCodes;
    private final List<String> equipmentCodes;
    private final MeasurementType measurementType;
    private final @Nullable ExerciseCharacter character;
    private final @Nullable MovementType movementType;
    private final @Nullable Difficulty difficulty;
    private final @Nullable Laterality laterality;
    private final @Nullable UUID imageMediaId;

    @Builder
    public SeedExerciseCommand(
            String externalId,
            String name,
            @Nullable String description,
            @Nullable String commonMistakes,
            String primaryMuscleCode,
            List<String> secondaryMuscleCodes,
            List<String> equipmentCodes,
            MeasurementType measurementType,
            @Nullable ExerciseCharacter character,
            @Nullable MovementType movementType,
            @Nullable Difficulty difficulty,
            @Nullable Laterality laterality,
            @Nullable UUID imageMediaId
    ) {
        this.externalId = requireText(externalId, "externalId");
        this.name = requireText(name, "name");
        this.description = description;
        this.commonMistakes = commonMistakes;
        this.primaryMuscleCode = requireText(primaryMuscleCode, "primaryMuscleCode");
        this.secondaryMuscleCodes = List.copyOf(secondaryMuscleCodes);
        this.equipmentCodes = List.copyOf(equipmentCodes);
        this.measurementType = Objects.requireNonNull(measurementType, "measurementType");
        this.character = character;
        this.movementType = movementType;
        this.difficulty = difficulty;
        this.laterality = laterality;
        this.imageMediaId = imageMediaId;
    }

    private static String requireText(String value, String field) {
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}
