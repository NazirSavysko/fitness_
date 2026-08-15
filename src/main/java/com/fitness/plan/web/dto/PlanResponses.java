package com.fitness.plan.web.dto;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.domain.PlanGoal;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanLevel;
import com.fitness.plan.internal.domain.PlanStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Every response body of the module. No entity ever reaches this layer. */
public final class PlanResponses {

    private PlanResponses() {
    }

    public record PlanResponse(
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

    public record PlanTreeResponse(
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
            List<DayResponse> days
    ) {

        public PlanTreeResponse {
            days = List.copyOf(days);
        }
    }

    public record DayResponse(
            UUID id,
            UUID planId,
            String name,
            int orderIndex,
            @Nullable String note,
            List<BlockResponse> blocks
    ) {

        public DayResponse {
            blocks = List.copyOf(blocks);
        }
    }

    public record BlockResponse(
            UUID id,
            BlockType type,
            int orderIndex,
            int rounds,
            int restAfterRoundSec,
            int restInsideRoundSec,
            @Nullable String note,
            List<ExerciseResponse> exercises
    ) {

        public BlockResponse {
            exercises = List.copyOf(exercises);
        }
    }

    /**
     * {@code sets} always holds the effective list, simple mode expanded, and {@code detailedMode}
     * tells the builder which editor to show. There is one representation of sets, not two.
     */
    public record ExerciseResponse(
            UUID id,
            UUID exerciseId,
            String exerciseName,
            MeasurementType measurementType,
            int orderIndex,
            @Nullable Integer targetRepsMin,
            @Nullable Integer targetRepsMax,
            @Nullable BigDecimal targetWeightKg,
            @Nullable BigDecimal targetPercentOfOneRepMax,
            @Nullable Integer targetDurationSec,
            @Nullable BigDecimal targetDistanceM,
            @Nullable String tempo,
            @Nullable Integer restSec,
            int effectiveRestSec,
            boolean lastSetToFailure,
            SetTechnique plannedTechnique,
            @Nullable String note,
            boolean detailedMode,
            List<UUID> alternativeExerciseIds,
            List<SetResponse> sets
    ) {

        public ExerciseResponse {
            alternativeExerciseIds = List.copyOf(alternativeExerciseIds);
            sets = List.copyOf(sets);
        }
    }

    public record SetResponse(
            int orderIndex,
            SetPurpose purpose,
            SetTechnique technique,
            boolean toFailure,
            boolean forcedReps,
            boolean cheating,
            List<StepResponse> steps
    ) {

        public SetResponse {
            steps = List.copyOf(steps);
        }
    }

    public record StepResponse(
            int orderIndex,
            @Nullable BigDecimal weightKg,
            @Nullable Integer repsMin,
            @Nullable Integer repsMax,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }
}
