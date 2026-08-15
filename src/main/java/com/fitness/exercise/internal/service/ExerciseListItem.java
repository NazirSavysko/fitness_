package com.fitness.exercise.internal.service;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseListItem(
        UUID id,
        String name,
        ReferenceView primaryMuscleGroup,
        List<ReferenceView> equipment,
        @Nullable UUID imageMediaId,
        boolean favourite,
        boolean custom
) {
}
