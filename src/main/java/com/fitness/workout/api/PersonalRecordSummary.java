package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One personal record.
 *
 * <p>{@code justSet} marks a record established by the session being reported. docs/08 §8.5 calls
 * beating a record the main motivating moment of the product and says it must not wait for the end
 * of the session, so the finish response carries these already flagged.
 */
public record PersonalRecordSummary(
        UUID exerciseId,
        @Nullable String exerciseName,
        RecordType recordType,
        BigDecimal value,
        @Nullable UUID workoutSetId,
        Instant achievedAt,
        boolean justSet
) {

    public PersonalRecordSummary {
        Objects.requireNonNull(exerciseId, "exerciseId");
        Objects.requireNonNull(recordType, "recordType");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(achievedAt, "achievedAt");
    }
}
