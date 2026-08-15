package com.fitness.plan.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One block of a training day. The level exists for every exercise, including a plain one. */
public record PlanBlockSnapshot(
        UUID planBlockId,
        BlockType type,
        int orderIndex,
        int rounds,
        int restAfterRoundSec,
        int restInsideRoundSec,
        @Nullable String note,
        List<PlanExerciseSnapshot> exercises
) {

    public PlanBlockSnapshot {
        Objects.requireNonNull(planBlockId, "planBlockId");
        Objects.requireNonNull(type, "type");
        exercises = List.copyOf(exercises);
    }
}
