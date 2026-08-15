package com.fitness.plan.api;

import java.util.Objects;
import java.util.UUID;

/** A day of the active programme as it appears in a picker, without loading its content. */
public record PlanDaySummary(
        UUID planDayId,
        UUID planId,
        String name,
        int orderIndex,
        int blockCount,
        int exerciseCount
) {

    public PlanDaySummary {
        Objects.requireNonNull(planDayId, "planDayId");
        Objects.requireNonNull(planId, "planId");
        Objects.requireNonNull(name, "name");
    }
}
