package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.PlanGoal;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanLevel;
import com.fitness.plan.internal.domain.PlanStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The whole programme in one response, which the builder screen renders in a single request. */
public record PlanTreeView(
        UUID id,
        UUID ownerUserId,
        UUID authorUserId,
        String name,
        @Nullable String description,
        @Nullable PlanGoal goal,
        @Nullable PlanLevel level,
        @Nullable Integer durationWeeks,
        PlanKind kind,
        PlanStatus status,
        Instant createdAt,
        Instant updatedAt,
        long version,
        List<PlanDayView> days
) {

    public PlanTreeView {
        days = List.copyOf(days);
    }
}
