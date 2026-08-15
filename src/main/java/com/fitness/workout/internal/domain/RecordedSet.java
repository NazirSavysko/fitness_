package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One recorded set as the client submits it.
 *
 * <p>The rules of docs/06 §6.5 are enforced here rather than in a controller, because a session may
 * have spent hours on a phone with no server to validate it and arrives all at once:
 *
 * <ul>
 *   <li>an ordinary set has exactly one step;</li>
 *   <li>a dropset or a rest-pause has two to five, and reducing one to a single step turns it back
 *       into an ordinary set;</li>
 *   <li>a dropset drops strictly — if the weight does not fall it is not a dropset;</li>
 *   <li>a rest-pause keeps the same weight throughout — if it falls it is a dropset.</li>
 * </ul>
 */
public record RecordedSet(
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
        List<RecordedStep> steps
) {

    public RecordedSet {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(technique, "technique");
        roundNumber = WorkoutNumbers.required(
                roundNumber, WorkoutLimits.MIN_ROUNDS, WorkoutLimits.MAX_ROUNDS, "roundNumber");
        rpe = WorkoutNumbers.inRange(rpe, WorkoutLimits.MIN_RPE, WorkoutLimits.MAX_RPE, "rpe");
        restTakenSec = WorkoutNumbers.inRange(
                restTakenSec, 0, WorkoutLimits.MAX_REST_TAKEN_SEC, "restTakenSec");
        plannedWeightKg = WorkoutNumbers.inRange(
                plannedWeightKg, WorkoutLimits.MIN_WEIGHT_KG, WorkoutLimits.MAX_WEIGHT_KG, "plannedWeightKg");
        plannedReps = WorkoutNumbers.inRange(
                plannedReps, WorkoutLimits.MIN_REPS, WorkoutLimits.MAX_REPS, "plannedReps");
        steps = List.copyOf(steps);

        if (steps.size() > WorkoutLimits.MAX_STEPS) {
            throw new IllegalArgumentException(
                    "A set may contain at most " + WorkoutLimits.MAX_STEPS + " steps");
        }
        // A set copied from the plan at start carries no steps yet: it is an intention, and the
        // steps arrive only when somebody actually performs it. The technique rules apply to what
        // was done, so they wait until there is something to check.
        if (!steps.isEmpty()) {
            if (technique != SetTechnique.NORMAL && steps.size() == 1) {
                technique = SetTechnique.NORMAL;
            }
            switch (technique) {
                case NORMAL -> {
                    if (steps.size() > 1) {
                        throw new IllegalArgumentException("An ordinary set has exactly one step");
                    }
                }
                case DROPSET -> requireStrictlyDescending(steps);
                case REST_PAUSE -> requireEqualWeights(steps);
            }
        }
    }

    /** Whether this set was actually performed, as opposed to merely planned at start. */
    public boolean performed() {
        return !steps.isEmpty();
    }

    public void requireCompatibleWith(MeasurementType measurementType) {
        steps.forEach(step -> step.requireCompatibleWith(measurementType));
    }

    public boolean working() {
        return purpose == SetPurpose.WORKING;
    }

    /** docs/08 §8.1: the tonnage of a set sums all of its steps, dropped weights included. */
    public @Nullable BigDecimal tonnage(MeasurementType measurementType) {
        BigDecimal total = null;
        for (RecordedStep step : steps) {
            BigDecimal stepTonnage = step.tonnage(measurementType).orElse(null);
            if (stepTonnage != null) {
                total = total == null ? stepTonnage : total.add(stepTonnage);
            }
        }
        return total;
    }

    /** docs/08 §8.2: the repetitions of a set sum all of its steps. */
    public @Nullable Integer totalReps(MeasurementType measurementType) {
        return switch (measurementType) {
            case WEIGHT_REPS, REPS_ONLY -> {
                int total = 0;
                boolean any = false;
                for (RecordedStep step : steps) {
                    if (step.reps() != null) {
                        total += step.reps();
                        any = true;
                    }
                }
                yield any ? total : null;
            }
            case TIME, DISTANCE_TIME -> null;
        };
    }

    private static void requireStrictlyDescending(List<RecordedStep> steps) {
        requireTechniqueStepCount(steps);
        for (int index = 1; index < steps.size(); index++) {
            BigDecimal previous = steps.get(index - 1).weightKg();
            BigDecimal current = steps.get(index).weightKg();
            if (previous == null || current == null || current.compareTo(previous) >= 0) {
                throw new IllegalArgumentException(
                        "Each step of a dropset must be lighter than the one before it");
            }
        }
    }

    private static void requireEqualWeights(List<RecordedStep> steps) {
        requireTechniqueStepCount(steps);
        BigDecimal first = steps.getFirst().weightKg();
        for (RecordedStep step : steps) {
            if (!WorkoutNumbers.sameNumber(first, step.weightKg())) {
                throw new IllegalArgumentException("Every step of a rest-pause carries the same weight");
            }
        }
    }

    private static void requireTechniqueStepCount(List<RecordedStep> steps) {
        if (steps.size() < WorkoutLimits.MIN_TECHNIQUE_STEPS) {
            throw new IllegalArgumentException(
                    "A dropset or a rest-pause needs at least "
                            + WorkoutLimits.MIN_TECHNIQUE_STEPS + " steps");
        }
    }
}
