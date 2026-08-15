package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.ExerciseTargets;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The planned parameters of one exercise. A replacement catalogue exercise swaps which movement is
 * planned while keeping the parameters, as docs/05 §5.6 asks.
 */
public record UpdatePlanExerciseCommand(
        @Nullable UUID replacementExerciseId,
        ExerciseTargets targets,
        List<UUID> alternativeExerciseIds
) {

    public UpdatePlanExerciseCommand {
        alternativeExerciseIds = List.copyOf(alternativeExerciseIds);
    }
}
