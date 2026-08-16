package com.fitness.workout.internal.metrics;

import com.fitness.exercise.api.MeasurementType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Every formula in docs/08, and nothing else.
 *
 * <p>No Spring, no repository, no entity: records in, records out. That is what makes the shared
 * vector file in {@code docs/testdata/metric-vectors.json} possible, and what lets the same
 * arithmetic be ported to the client so a person sees their numbers the moment they mark a set.
 *
 * <p>The three rules that are easiest to get wrong, all from §8.4:
 *
 * <ul>
 *   <li><strong>Strength uses the first step only</strong>, while tonnage sums every step. The
 *       later steps of a dropset are performed past failure with reduced weight; counting them
 *       would report a forty-percent collapse where nothing collapsed.</li>
 *   <li><strong>Warm-ups take no part at all</strong> — not as the base set, not as a measured one.</li>
 *   <li><strong>Fewer than two working sets means null</strong>, not zero. There is nothing to
 *       compare against yet.</li>
 * </ul>
 */
public final class MetricCalculator {

    private static final BigDecimal EPLEY_DIVISOR = BigDecimal.valueOf(30);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private MetricCalculator() {
    }

    /**
     * docs/08 §8.4: {@code weight × (1 + reps / 30)}, the Epley estimate, so that 100 kg × 5 and
     * 90 kg × 8 can be compared at all.
     *
     * <p>For {@code REPS_ONLY} there is no weight to scale, so the repetition count stands in for
     * strength. For {@code TIME} and {@code DISTANCE_TIME} nothing comparable exists.
     */
    public static @Nullable BigDecimal estimatedStrength(
            MeasurementType measurementType, MetricInputs.@Nullable Step openingStep) {
        if (openingStep == null) {
            return null;
        }
        return switch (measurementType) {
            case WEIGHT_REPS -> {
                BigDecimal weight = openingStep.weightKg();
                Integer reps = openingStep.reps();
                if (weight == null || reps == null) {
                    yield null;
                }
                BigDecimal factor = BigDecimal.ONE.add(
                        BigDecimal.valueOf(reps).divide(EPLEY_DIVISOR, MetricRounding.WORKING));
                yield weight.multiply(factor, MetricRounding.WORKING);
            }
            case REPS_ONLY -> openingStep.reps() == null
                    ? null
                    : BigDecimal.valueOf(openingStep.reps());
            case TIME, DISTANCE_TIME -> null;
        };
    }

    /** docs/08 §8.1–8.4, for one exercise. Fatigue is never compared across exercises. */
    public static ExerciseMetrics forExercise(
            MeasurementType measurementType, List<MetricInputs.Set> sets) {
        List<SetMetrics> perSet = new ArrayList<>(sets.size());
        List<BigDecimal> workingFatigue = new ArrayList<>();

        BigDecimal exerciseTonnage = null;
        Integer exerciseReps = null;
        int workingSets = 0;

        // The base is the strongest working set performed so far, and it moves: a set stronger than
        // everything before it becomes the new base and is itself measured at zero.
        BigDecimal base = null;
        BigDecimal lastFatigue = null;
        int baseIndex = -1;

        for (MetricInputs.Set set : sets) {
            if (!set.performed()) {
                perSet.add(SetMetrics.none());
                continue;
            }
            BigDecimal tonnage = tonnage(measurementType, set);
            Integer reps = totalReps(measurementType, set);
            BigDecimal strength = estimatedStrength(measurementType, set.openingStep());

            if (!set.working()) {
                // A warm-up carries its own tonnage but enters no total and no comparison.
                perSet.add(new SetMetrics(
                        MetricRounding.tonnage(tonnage), reps, MetricRounding.strength(strength), null));
                continue;
            }

            workingSets++;
            if (tonnage != null) {
                exerciseTonnage = exerciseTonnage == null ? tonnage : exerciseTonnage.add(tonnage);
            }
            if (reps != null) {
                exerciseReps = exerciseReps == null ? reps : exerciseReps + reps;
            }

            BigDecimal fatigue = null;
            if (strength != null) {
                if (base == null || strength.compareTo(base) > 0) {
                    base = strength;
                    baseIndex = workingFatigue.size();
                    fatigue = BigDecimal.ZERO;
                } else {
                    fatigue = HUNDRED.subtract(
                            strength.multiply(HUNDRED, MetricRounding.WORKING)
                                    .divide(base, MetricRounding.WORKING));
                }
                workingFatigue.add(fatigue);
                lastFatigue = fatigue;
            }
            perSet.add(new SetMetrics(
                    MetricRounding.tonnage(tonnage),
                    reps,
                    MetricRounding.strength(strength),
                    MetricRounding.fatigue(fatigue)));
        }

        // With one working set there is nothing to compare against, so there is no fatigue anywhere
        // in this exercise — not on the set either. The client shows a dash.
        boolean comparable = workingFatigue.size() >= 2;
        if (!comparable) {
            perSet.replaceAll(set -> new SetMetrics(
                    set.tonnageKg(), set.totalReps(), set.estimatedStrength(), null));
        }
        return new ExerciseMetrics(
                MetricRounding.tonnage(exerciseTonnage),
                exerciseReps,
                workingSets,
                comparable ? MetricRounding.fatigue(lastFatigue) : null,
                comparable ? MetricRounding.fatigue(meanExcludingBase(workingFatigue, baseIndex)) : null,
                perSet);
    }

    /**
     * docs/08 §8.4: the mean of the exercise fatigues, over the exercises where one is defined. An
     * empty input is null, never zero.
     */
    public static @Nullable BigDecimal sessionFatigueIndex(List<@Nullable BigDecimal> exerciseFatigue) {
        List<BigDecimal> defined = exerciseFatigue.stream().filter(java.util.Objects::nonNull).toList();
        return defined.isEmpty() ? null : MetricRounding.fatigue(mean(defined));
    }

    /** docs/08 §8.1: the tonnage of a set sums every step, dropped weights included. */
    public static @Nullable BigDecimal tonnage(
            MeasurementType measurementType, MetricInputs.Set set) {
        return switch (measurementType) {
            case WEIGHT_REPS -> {
                BigDecimal total = null;
                for (MetricInputs.Step step : set.steps()) {
                    if (step.weightKg() == null || step.reps() == null) {
                        continue;
                    }
                    BigDecimal stepTonnage =
                            step.weightKg().multiply(BigDecimal.valueOf(step.reps()));
                    total = total == null ? stepTonnage : total.add(stepTonnage);
                }
                yield total;
            }
            case REPS_ONLY, TIME, DISTANCE_TIME -> null;
        };
    }

    /** docs/08 §8.2: the repetitions of a set sum every step. */
    public static @Nullable Integer totalReps(
            MeasurementType measurementType, MetricInputs.Set set) {
        return switch (measurementType) {
            case WEIGHT_REPS, REPS_ONLY -> {
                Integer total = null;
                for (MetricInputs.Step step : set.steps()) {
                    if (step.reps() != null) {
                        total = total == null ? step.reps() : total + step.reps();
                    }
                }
                yield total;
            }
            case TIME, DISTANCE_TIME -> null;
        };
    }

    /**
     * The base set is the reference, so measuring it against itself would drag the average towards
     * zero and make a hard exercise look easy.
     */
    private static @Nullable BigDecimal meanExcludingBase(
            List<BigDecimal> workingFatigue, int baseIndex) {
        List<BigDecimal> measured = new ArrayList<>(workingFatigue.size());
        for (int index = 0; index < workingFatigue.size(); index++) {
            // The base is the strongest set overall, which is not always the first one: a set that
            // overtakes an earlier one takes the role, and the earlier one is then measured like
            // any other.
            if (index != baseIndex) {
                measured.add(workingFatigue.get(index));
            }
        }
        return measured.isEmpty() ? null : mean(measured);
    }

    private static BigDecimal mean(List<BigDecimal> values) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            total = total.add(value);
        }
        return total.divide(BigDecimal.valueOf(values.size()), MetricRounding.WORKING);
    }
}
