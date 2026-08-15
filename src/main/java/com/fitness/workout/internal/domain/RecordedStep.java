package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** One step of a recorded set. Weight and repetitions exist here and nowhere else. */
public record RecordedStep(
        @Nullable BigDecimal weightKg,
        @Nullable Integer reps,
        @Nullable Integer durationSec,
        @Nullable BigDecimal distanceM
) {

    public RecordedStep {
        weightKg = WorkoutNumbers.inRange(
                weightKg, WorkoutLimits.MIN_WEIGHT_KG, WorkoutLimits.MAX_WEIGHT_KG, "weightKg");
        reps = WorkoutNumbers.inRange(reps, WorkoutLimits.MIN_REPS, WorkoutLimits.MAX_REPS, "reps");
        durationSec = WorkoutNumbers.inRange(durationSec, 1, WorkoutLimits.MAX_DURATION_SEC, "durationSec");
        distanceM = WorkoutNumbers.inRange(
                distanceM, WorkoutLimits.MIN_DISTANCE_M, WorkoutLimits.MAX_DISTANCE_M, "distanceM");
    }

    /**
     * docs/05 §5.10: the measurement type of the exercise decides which values a step may carry.
     * Checked on ingestion because the client may have been offline and unvalidated for hours.
     */
    public void requireCompatibleWith(MeasurementType measurementType) {
        List<String> unexpected = switch (measurementType) {
            case WEIGHT_REPS -> named("durationSec", durationSec != null, "distanceM", distanceM != null);
            case REPS_ONLY -> named(
                    "weightKg", weightKg != null, "durationSec", durationSec != null,
                    "distanceM", distanceM != null);
            case TIME -> named("weightKg", weightKg != null, "reps", reps != null,
                    "distanceM", distanceM != null);
            case DISTANCE_TIME -> named("weightKg", weightKg != null, "reps", reps != null);
        };
        if (!unexpected.isEmpty()) {
            throw new IllegalArgumentException(
                    "Step values " + unexpected + " do not match measurement type " + measurementType);
        }
    }

    /** The kilograms this step moved, or empty when the exercise is not measured in weight. */
    java.util.Optional<BigDecimal> tonnage(MeasurementType measurementType) {
        return switch (measurementType) {
            case WEIGHT_REPS -> weightKg == null || reps == null
                    ? java.util.Optional.empty()
                    : java.util.Optional.of(weightKg.multiply(BigDecimal.valueOf(reps)));
            case REPS_ONLY, TIME, DISTANCE_TIME -> java.util.Optional.empty();
        };
    }

    private static List<String> named(Object... pairs) {
        List<String> names = new java.util.ArrayList<>(pairs.length / 2);
        for (int index = 0; index < pairs.length; index += 2) {
            if (Boolean.TRUE.equals(pairs[index + 1])) {
                names.add((String) pairs[index]);
            }
        }
        return List.copyOf(names);
    }
}
