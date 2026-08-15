package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One recorded session as another module sees it.
 *
 * <p>Tonnage and repetitions are {@code null} rather than zero when the session holds nothing they
 * apply to — a session of planks and runs has no tonnage, and a chart must be able to tell that
 * apart from a session where nothing was lifted.
 */
public record WorkoutSummary(
        UUID workoutId,
        UUID userId,
        @Nullable UUID planId,
        @Nullable UUID planDayId,
        String dayName,
        WorkoutStatus status,
        Instant startedAt,
        @Nullable Instant finishedAt,
        LocalDate workoutDate,
        @Nullable BigDecimal totalTonnageKg,
        @Nullable Integer totalReps,
        @Nullable Integer totalSets,
        @Nullable Integer durationSec
) {

    public WorkoutSummary {
        Objects.requireNonNull(workoutId, "workoutId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(dayName, "dayName");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(workoutDate, "workoutDate");
    }
}
