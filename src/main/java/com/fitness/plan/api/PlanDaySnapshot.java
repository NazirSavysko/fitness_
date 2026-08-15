package com.fitness.plan.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The complete frozen structure of one training day.
 *
 * <p>This is the contract {@code workout} copies wholesale into a session at start
 * (docs/07 §7.2, docs/31 item 18). Three properties are load bearing:
 *
 * <ul>
 *   <li>it is a tree of plain records — no entities, no lazy references, nothing that needs an
 *       open persistence context to read;</li>
 *   <li>simple mode is already expanded into concrete planned sets, so a caller never has to know
 *       that two ways of specifying sets exist;</li>
 *   <li>it carries everything needed to render and to freeze, including the catalogue name and
 *       measurement type of every exercise.</li>
 * </ul>
 */
public record PlanDaySnapshot(
        UUID planId,
        UUID planDayId,
        UUID ownerUserId,
        String planName,
        String dayName,
        int orderIndex,
        @Nullable String note,
        List<PlanBlockSnapshot> blocks
) {

    public PlanDaySnapshot {
        Objects.requireNonNull(planId, "planId");
        Objects.requireNonNull(planDayId, "planDayId");
        Objects.requireNonNull(ownerUserId, "ownerUserId");
        Objects.requireNonNull(planName, "planName");
        Objects.requireNonNull(dayName, "dayName");
        blocks = List.copyOf(blocks);
    }
}
