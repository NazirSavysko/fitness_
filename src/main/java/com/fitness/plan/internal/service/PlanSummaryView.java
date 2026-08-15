package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.PlanGoal;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanLevel;
import com.fitness.plan.internal.domain.PlanStatus;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A programme as it appears in a list, without its content. */
public record PlanSummaryView(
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
        int dayCount,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
}
