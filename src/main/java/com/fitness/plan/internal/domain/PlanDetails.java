package com.fitness.plan.internal.domain;

import org.jspecify.annotations.Nullable;

/** The descriptive fields of a programme (docs/05 §5.3). */
public record PlanDetails(
        String name,
        @Nullable String description,
        @Nullable PlanGoal goal,
        @Nullable PlanLevel level,
        @Nullable Integer durationWeeks
) {

    public PlanDetails {
        name = PlanText.required(name, PlanLimits.MAX_NAME_LENGTH, "name");
        description = PlanText.optional(description, PlanLimits.MAX_DESCRIPTION_LENGTH, "description");
        durationWeeks = Ranges.inRange(
                durationWeeks, PlanLimits.MIN_DURATION_WEEKS, PlanLimits.MAX_DURATION_WEEKS, "durationWeeks");
    }

    public PlanDetails renamedTo(String newName) {
        return new PlanDetails(newName, description, goal, level, durationWeeks);
    }
}
