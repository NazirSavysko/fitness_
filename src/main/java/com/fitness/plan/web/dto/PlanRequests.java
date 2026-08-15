package com.fitness.plan.web.dto;

import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.domain.PlanGoal;
import com.fitness.plan.internal.domain.PlanLevel;
import com.fitness.plan.web.validation.BlockConfigurationInput;
import com.fitness.plan.web.validation.ConsistentBlockConfiguration;
import com.fitness.plan.web.validation.DescendingStepWeights;
import com.fitness.plan.web.validation.EqualStepWeights;
import com.fitness.plan.web.validation.MeasurementCompatibleTargets;
import com.fitness.plan.web.validation.MeasurementTargetsInput;
import com.fitness.plan.web.validation.StepWeightsInput;
import com.fitness.plan.web.validation.ValidRepRange;
import com.fitness.plan.web.validation.ValidTempo;
import com.fitness.shared.validation.NoDuplicateIds;
import com.fitness.shared.validation.SafeRichText;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Every request body of the module, grouped so that the shapes can be compared at a glance. */
public final class PlanRequests {

    private PlanRequests() {
    }

    /** Create or rename a programme. The same shape serves both. */
    public record PlanDetailsRequest(
            @NotBlank @Size(max = 100) String name,
            @Nullable @SafeRichText(max = 1000) String description,
            @Nullable PlanGoal goal,
            @Nullable PlanLevel level,
            @Nullable @Min(1) @Max(52) Integer durationWeeks
    ) {
    }

    public record CopyPlanRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record SaveAsTemplateRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record ApplyTemplateRequest(
            @NotNull UUID clientId,
            @Nullable @Size(max = 100) String name
    ) {
    }

    public record DayRequest(
            @NotBlank @Size(max = 100) String name,
            @Nullable @SafeRichText(max = 1000) String note
    ) {
    }

    public record CopyDayRequest(@Nullable UUID targetPlanId) {
    }

    /**
     * A complete ordered list of identifiers rather than "move X to position N": simpler,
     * idempotent, and incapable of leaving a gap.
     */
    public record ReorderRequest(
            @NotNull @Size(min = 1, max = 200) @NoDuplicateIds List<@NotNull UUID> orderedIds
    ) {
    }

    /** Adds a catalogue exercise to a day, which creates a single block, or to an existing block. */
    @ValidRepRange
    @MeasurementCompatibleTargets
    public record AddExerciseRequest(
            @NotNull UUID exerciseId,
            @Nullable @Min(1) @Max(200) Integer targetRepsMin,
            @Nullable @Min(1) @Max(200) Integer targetRepsMax,
            @Nullable @DecimalMin("0") @DecimalMax("500") BigDecimal targetWeightKg,
            @Nullable @DecimalMin("1") @DecimalMax("200") BigDecimal targetPercentOfOneRepMax,
            @Nullable @Min(1) @Max(86400) Integer targetDurationSec,
            @Nullable @DecimalMin("0") @DecimalMax("100000") BigDecimal targetDistanceM,
            @Nullable @ValidTempo String tempo,
            @Nullable @Min(0) @Max(600) Integer restSec,
            @Nullable Boolean lastSetToFailure,
            @Nullable SetTechnique plannedTechnique,
            @Nullable @SafeRichText(max = 1000) String note,
            @Nullable @Min(1) @Max(20) Integer rounds,
            @Nullable @Min(0) @Max(600) Integer restAfterRoundSec,
            @Nullable @Size(max = 5) @NoDuplicateIds List<@NotNull UUID> alternativeExerciseIds
    ) implements MeasurementTargetsInput {
    }

    /**
     * Changes the planned parameters. A supplied {@code exerciseId} swaps which movement is planned
     * while keeping those parameters (docs/05 §5.6); omitting it leaves the movement alone.
     */
    @ValidRepRange
    @MeasurementCompatibleTargets
    public record UpdateExerciseRequest(
            @Nullable UUID exerciseId,
            @Nullable @Min(1) @Max(200) Integer targetRepsMin,
            @Nullable @Min(1) @Max(200) Integer targetRepsMax,
            @Nullable @DecimalMin("0") @DecimalMax("500") BigDecimal targetWeightKg,
            @Nullable @DecimalMin("1") @DecimalMax("200") BigDecimal targetPercentOfOneRepMax,
            @Nullable @Min(1) @Max(86400) Integer targetDurationSec,
            @Nullable @DecimalMin("0") @DecimalMax("100000") BigDecimal targetDistanceM,
            @Nullable @ValidTempo String tempo,
            @Nullable @Min(0) @Max(600) Integer restSec,
            @Nullable Boolean lastSetToFailure,
            @Nullable SetTechnique plannedTechnique,
            @Nullable @SafeRichText(max = 1000) String note,
            @Nullable @Size(max = 5) @NoDuplicateIds List<@NotNull UUID> alternativeExerciseIds
    ) implements MeasurementTargetsInput {
    }

    @ConsistentBlockConfiguration
    public record UpdateBlockRequest(
            @Nullable Integer rounds,
            @Nullable Integer restAfterRoundSec,
            @Nullable Integer restInsideRoundSec,
            @Nullable Boolean circuit,
            @Nullable @SafeRichText(max = 1000) String note
    ) implements BlockConfigurationInput {
    }

    public record MergeBlocksRequest(
            @NotNull @Size(min = 2, max = 10) @NoDuplicateIds List<@NotNull UUID> blockIds,
            @Nullable @Min(1) @Max(20) Integer rounds,
            @Nullable @Min(0) @Max(600) Integer restAfterRoundSec
    ) {
    }

    public record SetModeRequest(@NotNull SetMode mode) {

        /** docs/05 §5.6. */
        public enum SetMode {
            SIMPLE,
            DETAILED
        }
    }

    /** Planned sets are replaced whole; the list is short and the client already holds it. */
    public record ReplaceSetsRequest(
            @NotNull @Size(min = 1, max = 20) List<@NotNull @Valid PlannedSetRequest> sets
    ) {
    }

    @DescendingStepWeights
    @EqualStepWeights
    public record PlannedSetRequest(
            @NotNull SetPurpose purpose,
            @NotNull SetTechnique technique,
            @Nullable Boolean toFailure,
            @Nullable Boolean forcedReps,
            @Nullable Boolean cheating,
            @NotNull @Size(max = 5) List<@NotNull @Valid PlannedStepRequest> steps
    ) implements StepWeightsInput {
    }

    public record PlannedStepRequest(
            @Nullable @DecimalMin("0") @DecimalMax("500") BigDecimal weightKg,
            @Nullable @Min(1) @Max(200) Integer reps,
            @Nullable @Min(1) @Max(86400) Integer durationSec,
            @Nullable @DecimalMin("0") @DecimalMax("100000") BigDecimal distanceM
    ) implements StepWeightsInput.StepWeight {
    }
}
