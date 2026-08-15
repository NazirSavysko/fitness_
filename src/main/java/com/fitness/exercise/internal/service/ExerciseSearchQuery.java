package com.fitness.exercise.internal.service;

import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseSearchQuery(
        @Nullable String name,
        @Nullable UUID primaryMuscleGroupId,
        Set<UUID> equipmentIds,
        @Nullable ExerciseCharacter character,
        @Nullable Difficulty difficulty,
        boolean ownOnly,
        boolean favoritesOnly,
        String languageTag
) {
}
