package com.fitness.workout.web.dto;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.RecordType;
import com.fitness.workout.api.WorkoutStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Every response body of the module. No entity ever reaches this layer. */
public final class WorkoutResponses {

    private WorkoutResponses() {
    }

    /**
     * The answer to a start or a submission.
     *
     * <p>{@code alreadyRecorded} is the flag an offline client needs: the session was over before
     * this request arrived, nothing was written, and what comes back is the stored version.
     */
    public record IngestionResponse(
            boolean created,
            boolean alreadyRecorded,
            SessionResponse session,
            List<PersonalRecordResponse> personalRecords
    ) {

        public IngestionResponse {
            personalRecords = List.copyOf(personalRecords);
        }
    }

    /**
     * docs/08 §8.5: a new record is the main motivating moment of the product and must not wait for
     * the client to go and look for it, so finishing a session hands them straight back.
     */
    public record PersonalRecordResponse(
            UUID exerciseId,
            @Nullable String exerciseName,
            RecordType recordType,
            BigDecimal value,
            @Nullable UUID workoutSetId,
            Instant achievedAt,
            boolean justSet
    ) {
    }

    /** Reported when a second session is started while one is still running. */
    public record InProgressResponse(@Nullable UUID workoutId) {
    }

    /** docs/08 §8.7: how many weeks in a row this person has trained. */
    public record StreakResponse(int weeks) {
    }

    public record VideoTicketResponse(UUID mediaFileId, String uploadUrl, Instant expiresAt) {
    }

    public record StepResponse(
            int stepNumber,
            @Nullable BigDecimal weightKg,
            @Nullable Integer reps,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }

    public record VideoResponse(UUID id, UUID mediaFileId, @Nullable Instant uploadedAt) {
    }

    public record SetResponse(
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
            /**
             * docs/08 §8.4 and docs/09 §9.4 step 4: the drop against the best working set of this
             * exercise. Computed once when the session is saved and stored beside it, so this is
             * the stored number rather than one recomputed for the screen.
             */
            @Nullable BigDecimal fatiguePct,
            boolean performed,
            List<StepResponse> steps,
            List<VideoResponse> videos
    ) {

        public SetResponse {
            steps = List.copyOf(steps);
            videos = List.copyOf(videos);
        }
    }

    public record ExerciseResponse(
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
            /** docs/09 §9.4: the totals a trainer reads per exercise — last and average fatigue. */
            @Nullable BigDecimal fatigueLastPct,
            @Nullable BigDecimal fatigueAvgPct,
            List<SetResponse> sets
    ) {

        public ExerciseResponse {
            sets = List.copyOf(sets);
        }
    }

    /**
     * {@code completedRounds} is the block's own set count and the exercises below carry theirs.
     * docs/08 §8.3 is explicit that the two are different numbers and must never be added together.
     */
    public record BlockResponse(
            UUID id,
            BlockType type,
            int orderIndex,
            int plannedRounds,
            int completedRounds,
            int restAfterRoundSec,
            List<ExerciseResponse> exercises
    ) {

        public BlockResponse {
            exercises = List.copyOf(exercises);
        }
    }

    public record SessionResponse(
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
            /** docs/08 §8.4: the session's fatigue index, the number docs/09 §9.4 puts in the totals. */
            @Nullable BigDecimal fatigueIndex,
            long version,
            List<BlockResponse> blocks
    ) {

        public SessionResponse {
            blocks = List.copyOf(blocks);
        }
    }

    public record PerformedSetResponse(
            int setNumber,
            @Nullable BigDecimal weightKg,
            @Nullable Integer reps,
            @Nullable Integer durationSec,
            @Nullable BigDecimal distanceM
    ) {
    }

    public record LastPerformanceResponse(
            UUID exerciseId,
            UUID workoutId,
            Instant performedAt,
            List<PerformedSetResponse> sets
    ) {

        public LastPerformanceResponse {
            sets = List.copyOf(sets);
        }
    }
}
