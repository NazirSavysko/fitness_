package com.fitness.workout.web.dto;

import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.shared.validation.SafeRichText;
import com.fitness.shared.validation.ValidTimezone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Every request body of the module.
 *
 * <p>Boolean flags are boxed on purpose: an offline client omits what it has nothing to say about,
 * and an absent JSON property cannot be bound to a primitive.
 */
public final class WorkoutRequests {

    private WorkoutRequests() {
    }

    /**
     * Starting a session. {@code workoutId} is the client's, generated before any server contact,
     * and {@code planDayId} absent means a free session.
     */
    public record StartWorkoutRequest(
            @NotNull UUID workoutId,
            @Nullable UUID planDayId,
            @Nullable @Size(max = 100) String dayName,
            @NotNull Instant startedAt,
            @NotNull @NotBlank @ValidTimezone String timezone
    ) {
    }

    /**
     * The complete session. Not a delta: the client holds the only live copy while the session is
     * running and submits all of it, which is what makes resubmission safe.
     */
    public record SubmitWorkoutRequest(
            @Nullable UUID planDayId,
            @Nullable @Size(max = 100) String dayName,
            @NotNull Instant startedAt,
            @NotNull @NotBlank @ValidTimezone String timezone,
            @Nullable @SafeRichText(max = 2000) String note,
            @NotNull @Size(max = 60) List<@NotNull @Valid BlockRequest> blocks
    ) {
    }

    public record BlockRequest(
            @NotNull BlockType type,
            @NotNull @Min(1) @Max(20) Integer plannedRounds,
            @Nullable @Min(0) @Max(600) Integer restAfterRoundSec,
            @NotNull @Size(min = 1, max = 10) List<@NotNull @Valid ExerciseRequest> exercises
    ) {
    }

    public record ExerciseRequest(
            @NotNull UUID exerciseId,
            @Nullable @SafeRichText(max = 1000) String note,
            @Nullable Boolean skipped,
            @Nullable @Size(max = 50) List<@NotNull @Valid SetRequest> sets
    ) {
    }

    public record SetRequest(
            @Nullable @Min(1) @Max(20) Integer roundNumber,
            @NotNull SetPurpose purpose,
            @NotNull SetTechnique technique,
            @Nullable Boolean toFailure,
            @Nullable Boolean forcedReps,
            @Nullable Boolean cheating,
            @Nullable @DecimalMin("1") @DecimalMax("10") BigDecimal rpe,
            @Nullable Instant completedAt,
            @Nullable @Min(0) @Max(7200) Integer restTakenSec,
            @Nullable @DecimalMin("0") @DecimalMax("500") BigDecimal plannedWeightKg,
            @Nullable @Min(1) @Max(200) Integer plannedReps,
            @Nullable @Size(max = 5) List<@NotNull @Valid StepRequest> steps
    ) {
    }

    public record StepRequest(
            @Nullable @DecimalMin("0") @DecimalMax("500") BigDecimal weightKg,
            @Nullable @Min(1) @Max(200) Integer reps,
            @Nullable @Min(1) @Max(86400) Integer durationSec,
            @Nullable @DecimalMin("0") @DecimalMax("100000") BigDecimal distanceM
    ) {
    }

    public record FinishWorkoutRequest(@NotNull Instant finishedAt) {
    }

    public record VideoUploadRequest(
            @NotNull @NotBlank @Size(max = 100) String contentType,
            @NotNull @Min(1) Long sizeBytes,
            @NotNull @Min(1) Integer durationSec
    ) {
    }

    public record ConfirmVideoRequest(@NotNull UUID mediaFileId) {
    }
}
