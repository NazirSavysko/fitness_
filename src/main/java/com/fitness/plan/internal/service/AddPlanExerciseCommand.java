package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.ExerciseTargets;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Adds a catalogue exercise. Against a day it creates a {@code SINGLE} block around it; against an
 * existing block it joins that block, which turns a single into a superset.
 */
public record AddPlanExerciseCommand(
        UUID exerciseId,
        @Nullable ExerciseTargets targets,
        @Nullable Integer rounds,
        @Nullable Integer restAfterRoundSec,
        List<UUID> alternativeExerciseIds
) {

    public AddPlanExerciseCommand {
        alternativeExerciseIds = List.copyOf(alternativeExerciseIds);
    }
}
