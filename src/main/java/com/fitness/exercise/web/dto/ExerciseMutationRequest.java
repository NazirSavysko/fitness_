package com.fitness.exercise.web.dto;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import com.fitness.exercise.web.validation.ConsistentMeasurement;
import com.fitness.exercise.web.validation.ConsistentMeasurementInput;
import com.fitness.exercise.web.validation.KnownEquipment;
import com.fitness.exercise.web.validation.KnownMuscleGroup;
import com.fitness.exercise.web.validation.OnCreate;
import com.fitness.exercise.web.validation.ValidExerciseName;
import com.fitness.shared.validation.NoDuplicateIds;
import com.fitness.shared.validation.SafeRichText;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One definition shape is deliberately shared by create and update. Validation
 * groups carry the only difference: measurement type is mandatory on create;
 * on update it may be omitted and the service verifies an explicitly supplied
 * value against the persisted immutable value.
 */
@ConsistentMeasurement
public record ExerciseMutationRequest(
        @NotNull @ValidExerciseName String name,
        @Nullable @SafeRichText(max = 4000) String description,
        @Nullable @SafeRichText(max = 2000) String commonMistakes,
        @NotNull @KnownMuscleGroup UUID primaryMuscleGroupId,
        @NotNull @Size(max = 10) @NoDuplicateIds
        List<@NotNull @KnownMuscleGroup UUID> secondaryMuscleGroupIds,
        @NotNull @Size(min = 1, max = 10) @KnownEquipment @NoDuplicateIds
        List<@NotNull UUID> equipmentIds,
        @Nullable @NotNull(groups = OnCreate.class) MeasurementType measurementType,
        @Nullable ExerciseCharacter character,
        @Nullable MovementType movementType,
        @Nullable Difficulty difficulty,
        @Nullable Laterality laterality,
        @Nullable UUID imageMediaId,
        @NotNull @Size(max = 3) List<@NotNull @Valid VideoLinkRequest> videos,
        @NotNull @Size(max = 5) @NoDuplicateIds List<@NotNull UUID> alternativeExerciseIds
) implements ConsistentMeasurementInput {
}
