package com.fitness.exercise.web.dto;

import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.web.validation.KnownEquipment;
import com.fitness.exercise.web.validation.KnownMuscleGroup;
import com.fitness.shared.validation.NoDuplicateIds;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseSearchRequest(
        @Nullable @Size(max = 120) String query,
        @Nullable @KnownMuscleGroup UUID muscleGroupId,
        @KnownEquipment @NoDuplicateIds Set<UUID> equipmentIds,
        @Nullable ExerciseCharacter character,
        @Nullable Difficulty difficulty,
        boolean ownOnly,
        boolean favoritesOnly,
        @Min(0) int page,
        @Min(1) @Max(100) int size
) {

    public ExerciseSearchRequest {
        equipmentIds = equipmentIds == null ? Set.of() : Set.copyOf(equipmentIds);
    }
}
