package com.fitness.workout.internal.service;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.WorkoutStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The read model of one recorded session, grouped so the tree can be read at a glance. */
public final class WorkoutViews {

    private WorkoutViews() {
    }

    public record Step(
            int stepNumber,
            @Nullable BigDecimal weightKg,
            @Nullable Integer reps,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }

    public record Video(UUID id, UUID mediaFileId, @Nullable Instant uploadedAt) {
    }

    /**
     * {@code performed} separates a set that was copied from the plan and never done from one that
     * was: the first has no steps, and neither tonnage nor the set counter counts it.
     */
    public record Set(
            UUID id,
            int setNumber,
            int roundNumber,
            SetPurpose purpose,
            SetTechnique technique,
            boolean toFailure,
            boolean forcedReps,
            boolean cheating,
            @Nullable BigDecimal rpe,
            @Nullable Instant completedAt,
            @Nullable Integer restTakenSec,
            @Nullable BigDecimal plannedWeightKg,
            @Nullable Integer plannedReps,
            @Nullable BigDecimal tonnageKg,
            @Nullable Integer totalReps,
            @Nullable BigDecimal fatiguePct,
            boolean performed,
            List<Step> steps,
            List<Video> videos
    ) {

        public Set {
            steps = List.copyOf(steps);
            videos = List.copyOf(videos);
        }
    }

    public record Exercise(
            UUID id,
            UUID exerciseId,
            String exerciseName,
            MeasurementType measurementType,
            int orderIndex,
            @Nullable String note,
            boolean skipped,
            @Nullable BigDecimal tonnageKg,
            @Nullable Integer reps,
            @Nullable Integer workingSets,
            @Nullable BigDecimal fatigueLastPct,
            @Nullable BigDecimal fatigueAvgPct,
            List<Set> sets
    ) {

        public Exercise {
            sets = List.copyOf(sets);
        }
    }

    /**
     * {@code completedRounds} is the block's own set count; the exercises below carry theirs. The
     * two are different numbers and are never added together (docs/08 §8.3).
     */
    public record Block(
            UUID id,
            BlockType type,
            int orderIndex,
            int plannedRounds,
            int completedRounds,
            int restAfterRoundSec,
            List<Exercise> exercises
    ) {

        public Block {
            exercises = List.copyOf(exercises);
        }
    }

    public record Session(
            UUID id,
            UUID userId,
            @Nullable UUID planId,
            @Nullable UUID planDayId,
            String dayName,
            WorkoutStatus status,
            Instant startedAt,
            @Nullable Instant finishedAt,
            LocalDate workoutDate,
            String userTimezone,
            @Nullable String note,
            @Nullable BigDecimal totalTonnageKg,
            @Nullable Integer totalReps,
            @Nullable Integer totalSets,
            @Nullable Integer durationSec,
            @Nullable BigDecimal fatigueIndex,
            long version,
            List<Block> blocks
    ) {

        public Session {
            blocks = List.copyOf(blocks);
        }
    }
}
