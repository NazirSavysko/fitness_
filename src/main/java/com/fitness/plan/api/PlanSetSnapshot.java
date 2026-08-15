package com.fitness.plan.api;

import java.util.List;
import java.util.Objects;

/**
 * One concrete planned set. Simple mode is already expanded when this reaches a caller, so nothing
 * downstream has to know that simple mode exists.
 */
public record PlanSetSnapshot(
        int orderIndex,
        SetPurpose purpose,
        SetTechnique technique,
        boolean toFailure,
        boolean forcedReps,
        boolean cheating,
        List<PlanStepSnapshot> steps
) {

    public PlanSetSnapshot {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(technique, "technique");
        steps = List.copyOf(steps);
    }
}
