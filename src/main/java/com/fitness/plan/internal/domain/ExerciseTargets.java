package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The planned parameters of one exercise inside a block (docs/05 §5.6). In simple mode this is the
 * whole plan for that exercise; in detailed mode it still holds, and the per-set rows refine it.
 */
public record ExerciseTargets(
        @Nullable RepRange reps,
        @Nullable BigDecimal weightKg,
        @Nullable BigDecimal percentOfOneRepMax,
        @Nullable Integer durationSec,
        @Nullable BigDecimal distanceM,
        @Nullable Tempo tempo,
        @Nullable Integer restSec,
        boolean lastSetToFailure,
        SetTechnique plannedTechnique,
        @Nullable String note
) {

    public ExerciseTargets {
        Objects.requireNonNull(plannedTechnique, "plannedTechnique");
        weightKg = Ranges.inRange(weightKg, PlanLimits.MIN_WEIGHT_KG, PlanLimits.MAX_WEIGHT_KG, "weightKg");
        percentOfOneRepMax = Ranges.inRange(
                percentOfOneRepMax, PlanLimits.MIN_PERCENT_1RM, PlanLimits.MAX_PERCENT_1RM, "percentOfOneRepMax");
        distanceM = Ranges.inRange(distanceM, PlanLimits.MIN_DISTANCE_M, PlanLimits.MAX_DISTANCE_M, "distanceM");
        durationSec = Ranges.inRange(
                durationSec, PlanLimits.MIN_DURATION_SEC, PlanLimits.MAX_DURATION_SEC, "durationSec");
        restSec = Ranges.inRange(restSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restSec");
        note = PlanText.optional(note, PlanLimits.MAX_NOTE_LENGTH, "note");
    }

    /** docs/05 §5.8: what a freshly added exercise starts with. */
    public static ExerciseTargets defaults(
            MeasurementType measurementType, @Nullable ExerciseCharacter character) {
        return EMPTY.withDefaultsFor(measurementType, character);
    }

    private static final ExerciseTargets EMPTY = new ExerciseTargets(
            null, null, null, null, null, null, null, false, SetTechnique.NORMAL, null);

    /**
     * docs/05 §5.8: the builder does not make a person fill in every field, so whatever the request
     * left out is substituted here — field by field, not all or nothing. A request that names a
     * repetition count keeps it and still gets the rest interval it did not mention.
     *
     * <p>Weight is deliberately absent. §5.8 fills it from the last set of this exercise in the
     * person's history, and history belongs to {@code workout}, which sits above {@code plan} in
     * the dependency order of docs/20 §20.3. Where there is no history §5.8 asks for an empty
     * field, and that is what every caller of this method gets today.
     */
    public ExerciseTargets withDefaultsFor(
            MeasurementType measurementType, @Nullable ExerciseCharacter character) {
        RepRange defaultedReps = reps;
        if (defaultedReps == null && repsApply(measurementType)) {
            defaultedReps = RepRange.exactly(PlanLimits.DEFAULT_REPS);
        }
        Integer defaultedDuration = durationSec;
        if (defaultedDuration == null && durationApplies(measurementType)) {
            defaultedDuration = PlanLimits.DEFAULT_DURATION_SEC;
        }
        Integer defaultedRest = restSec == null ? defaultRestSec(character) : restSec;
        return new ExerciseTargets(
                defaultedReps,
                weightKg,
                percentOfOneRepMax,
                defaultedDuration,
                distanceM,
                tempo,
                defaultedRest,
                lastSetToFailure,
                plannedTechnique,
                note);
    }

    /** docs/05 §5.8: ninety seconds for an isolation movement, a hundred and twenty for a compound
     * one. An exercise whose character the catalogue does not record takes the shorter interval. */
    public static int defaultRestSec(@Nullable ExerciseCharacter character) {
        return character == ExerciseCharacter.COMPOUND
                ? PlanLimits.DEFAULT_COMPOUND_REST_SEC
                : PlanLimits.DEFAULT_REST_SEC;
    }

    private static boolean repsApply(MeasurementType measurementType) {
        return measurementType == MeasurementType.WEIGHT_REPS
                || measurementType == MeasurementType.REPS_ONLY;
    }

    private static boolean durationApplies(MeasurementType measurementType) {
        return measurementType == MeasurementType.TIME
                || measurementType == MeasurementType.DISTANCE_TIME;
    }

    public void requireCompatibleWith(MeasurementType measurementType) {
        List<String> violations = MeasurementTargets.violations(
                measurementType,
                reps != null,
                weightKg != null,
                percentOfOneRepMax != null,
                durationSec != null,
                distanceM != null);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(
                    "Targets " + violations + " do not match measurement type " + measurementType);
        }
    }
}
