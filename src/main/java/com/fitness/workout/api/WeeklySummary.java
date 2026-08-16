package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One week of training, as docs/09 §9.4 wants it on the trainer's client card: the row a trainer
 * reads in a second to see whether volume is rising and whether fatigue is piling up.
 *
 * <p>Weeks start on Monday and are grouped by the date the session had <em>where the person was
 * standing</em>, so a session started at 23:50 on a Sunday in Kyiv belongs to that week and not the
 * next one. Grouping by UTC would quietly move sessions across week boundaries for anybody not on
 * UTC, and the trainer's summary would disagree with what the client remembers doing.
 *
 * <p>Exposed here so the trainer view can reuse it without this being rebuilt.
 */
public record WeeklySummary(
        LocalDate weekStart,
        LocalDate weekEnd,
        int sessions,
        @Nullable BigDecimal totalTonnageKg,
        @Nullable Integer totalReps,
        @Nullable Integer totalSets,
        @Nullable BigDecimal fatigueIndex
) {

    public WeeklySummary {
        Objects.requireNonNull(weekStart, "weekStart");
        Objects.requireNonNull(weekEnd, "weekEnd");
    }
}
