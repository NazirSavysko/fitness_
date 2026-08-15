package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import java.util.ArrayList;
import java.util.List;

/**
 * docs/05 §5.10: the measurement type of the catalogue exercise decides which target fields exist
 * at all. One implementation serves the domain and the request validator, so a rejection from the
 * two never disagrees.
 */
public final class MeasurementTargets {

    public static final String REPS = "targetRepsMin";
    public static final String WEIGHT = "targetWeightKg";
    public static final String PERCENT = "targetPercentOfOneRepMax";
    public static final String DURATION = "targetDurationSec";
    public static final String DISTANCE = "targetDistanceM";

    private MeasurementTargets() {
    }

    /**
     * The target properties that must not be present for this measurement type, together with the
     * ones that are required and missing. Property names are returned so that a violation can be
     * reported on the offending path rather than on the object.
     */
    public static List<String> violations(
            MeasurementType measurementType,
            boolean hasReps,
            boolean hasWeight,
            boolean hasPercent,
            boolean hasDuration,
            boolean hasDistance
    ) {
        List<String> violations = new ArrayList<>(2);
        switch (measurementType) {
            case WEIGHT_REPS -> {
                if (!hasReps) {
                    violations.add(REPS);
                }
                if (hasDuration) {
                    violations.add(DURATION);
                }
                if (hasDistance) {
                    violations.add(DISTANCE);
                }
            }
            case REPS_ONLY -> {
                if (!hasReps) {
                    violations.add(REPS);
                }
                if (hasWeight) {
                    violations.add(WEIGHT);
                }
                if (hasPercent) {
                    violations.add(PERCENT);
                }
                if (hasDuration) {
                    violations.add(DURATION);
                }
                if (hasDistance) {
                    violations.add(DISTANCE);
                }
            }
            case TIME -> {
                if (hasReps) {
                    violations.add(REPS);
                }
                if (hasWeight) {
                    violations.add(WEIGHT);
                }
                if (hasPercent) {
                    violations.add(PERCENT);
                }
                if (hasDistance) {
                    violations.add(DISTANCE);
                }
            }
            // docs/05 §5.10 gives a distance exercise both a distance and a time.
            case DISTANCE_TIME -> {
                if (hasReps) {
                    violations.add(REPS);
                }
                if (hasWeight) {
                    violations.add(WEIGHT);
                }
                if (hasPercent) {
                    violations.add(PERCENT);
                }
            }
        }
        return List.copyOf(violations);
    }
}
