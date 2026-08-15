package com.fitness.plan.internal.service;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One training day of the builder tree. */
public record PlanDayView(
        UUID id,
        UUID planId,
        String name,
        int orderIndex,
        @Nullable String note,
        List<PlanBlockView> blocks
) {

    public PlanDayView {
        blocks = List.copyOf(blocks);
    }
}
