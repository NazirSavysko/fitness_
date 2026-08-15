package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One planned set as the client submits it, before it becomes a row.
 *
 * <p>The step rules of docs/06 §6.5 are enforced here, so they hold whichever request path
 * produced the set:
 *
 * <ul>
 *   <li>an ordinary set has exactly one step;</li>
 *   <li>a dropset or a rest-pause has two to five, and one step turns it back into an ordinary set;</li>
 *   <li>a set with no steps at all is the "technique planned, weights decided in the gym" case of
 *       docs/05 §5.7;</li>
 *   <li>a dropset drops strictly, a rest-pause keeps the same weight.</li>
 * </ul>
 */
public record PlannedSet(
        SetPurpose purpose,
        SetTechnique technique,
        boolean toFailure,
        boolean forcedReps,
        boolean cheating,
        List<PlannedStep> steps
) {

    public PlannedSet {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(technique, "technique");
        steps = List.copyOf(steps);
        if (steps.size() > PlanLimits.MAX_STEPS) {
            throw new IllegalArgumentException("A set may contain at most " + PlanLimits.MAX_STEPS + " steps");
        }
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

    public static PlannedSet working(SetTechnique technique, boolean toFailure, List<PlannedStep> steps) {
        return new PlannedSet(SetPurpose.WORKING, technique, toFailure, false, false, steps);
    }

    public void requireCompatibleWith(MeasurementType measurementType) {
        steps.forEach(step -> step.requireCompatibleWith(measurementType));
    }

    private static void requireStrictlyDescending(List<PlannedStep> steps) {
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

    private static void requireEqualWeights(List<PlannedStep> steps) {
        requireTechniqueStepCount(steps);
        if (steps.isEmpty()) {
            return;
        }
        BigDecimal first = steps.getFirst().weightKg();
        for (PlannedStep step : steps) {
            if (!sameWeight(first, step.weightKg())) {
                throw new IllegalArgumentException("Every step of a rest-pause carries the same weight");
            }
        }
    }

    private static void requireTechniqueStepCount(List<PlannedStep> steps) {
        if (!steps.isEmpty() && steps.size() < PlanLimits.MIN_TECHNIQUE_STEPS) {
            throw new IllegalArgumentException(
                    "A dropset or a rest-pause needs at least " + PlanLimits.MIN_TECHNIQUE_STEPS + " steps");
        }
    }

    private static boolean sameWeight(@Nullable BigDecimal left, @Nullable BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }
}
