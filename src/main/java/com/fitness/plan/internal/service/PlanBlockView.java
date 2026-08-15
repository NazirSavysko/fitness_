package com.fitness.plan.internal.service;

import com.fitness.plan.api.BlockType;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One block of the builder tree. */
public record PlanBlockView(
        UUID id,
        BlockType type,
        int orderIndex,
        int rounds,
        int restAfterRoundSec,
        int restInsideRoundSec,
        @Nullable String note,
        List<PlanExerciseView> exercises
) {

    public PlanBlockView {
        exercises = List.copyOf(exercises);
    }
}
