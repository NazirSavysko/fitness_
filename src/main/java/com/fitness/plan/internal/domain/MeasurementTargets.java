package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import java.util.ArrayList;
import java.util.List;

/**
 * docs/05 §5.10: the measurement type of the catalogue exercise decides which target fields exist
 * at all. One implementation serves the domain and the request validator, so a rejection from the
 * two never disagrees.
 *
 * <p>The two ask different questions, though, and conflating them was a defect. A <em>request</em>
 * may leave every target out — docs/05 §5.8 promises the server fills them in — so the validator
 * asks only whether what was sent contradicts the measurement type. A <em>stored</em> block has
 * been through those defaults already, so the domain additionally asks whether what must be there
 * is there. Absence is a question for the service, not for the request.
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
     * The target properties that are present but must not be, for this measurement type. Absence is
     * never reported: an omitted target is a target the service has yet to default (docs/05 §5.8).
     * Property names are returned so that a violation can be reported on the offending path rather
     * than on the object.
     */
    public static List<String> incompatibilities(
            MeasurementType measurementType,
            boolean hasReps,
            boolean hasWeight,
            boolean hasPercent,
            boolean hasDuration,
            boolean hasDistance
    ) {
        List<String> incompatible = new ArrayList<>(2);
        switch (measurementType) {
            case WEIGHT_REPS -> {
                if (hasDuration) {
                    incompatible.add(DURATION);
                }
                if (hasDistance) {
                    incompatible.add(DISTANCE);
                }
            }
            case REPS_ONLY -> {
                if (hasWeight) {
                    incompatible.add(WEIGHT);
                }
                if (hasPercent) {
                    incompatible.add(PERCENT);
                }
                if (hasDuration) {
                    incompatible.add(DURATION);
                }
                if (hasDistance) {
                    incompatible.add(DISTANCE);
                }
            }
            case TIME -> {
                if (hasReps) {
                    incompatible.add(REPS);
                }
                if (hasWeight) {
                    incompatible.add(WEIGHT);
                }
                if (hasPercent) {
                    incompatible.add(PERCENT);
                }
                if (hasDistance) {
                    incompatible.add(DISTANCE);
                }
            }
            // docs/05 §5.10 gives a distance exercise both a distance and a time.
            case DISTANCE_TIME -> {
                if (hasReps) {
                    incompatible.add(REPS);
                }
                if (hasWeight) {
                    incompatible.add(WEIGHT);
                }
                if (hasPercent) {
                    incompatible.add(PERCENT);
                }
            }
        }
        return List.copyOf(incompatible);
    }

    /**
     * Everything {@link #incompatibilities} reports, plus the targets this measurement type cannot
     * do without. For values that have already been defaulted and are about to be stored.
     */
    public static List<String> violations(
            MeasurementType measurementType,
            boolean hasReps,
            boolean hasWeight,
            boolean hasPercent,
            boolean hasDuration,
            boolean hasDistance
    ) {
        List<String> violations = new ArrayList<>(
                incompatibilities(measurementType, hasReps, hasWeight, hasPercent, hasDuration, hasDistance));
        boolean repsRequired = measurementType == MeasurementType.WEIGHT_REPS
                || measurementType == MeasurementType.REPS_ONLY;
        if (repsRequired && !hasReps) {
            violations.add(REPS);
        }
        return List.copyOf(violations);
    }
}
