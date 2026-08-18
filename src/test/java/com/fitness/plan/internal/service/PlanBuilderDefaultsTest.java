package com.fitness.plan.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.domain.ExerciseTargets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * docs/05 §5.8. Adding an exercise to a day substitutes the builder's defaults, and it does so
 * here rather than in the client.
 *
 * <p>This is the regression test for the defect the audit found: {@code POST /plan-days/{id}/blocks}
 * with nothing but an {@code exerciseId} was rejected with 400 MeasurementCompatibleTargets because
 * {@code targetRepsMin} was null. That pushed the numbers in §5.8 into React, where docs/22 §22.1
 * and docs/24 §24.2 forbid them, and where the mobile client would have had to repeat them.
 */
class PlanBuilderDefaultsTest {

    private static final UUID EXERCISE_ID = UUID.randomUUID();
    private static final UUID OWNER_ID = UUID.randomUUID();

    private final ExerciseFacade exercises = mock(ExerciseFacade.class);
    private final PlanExerciseSupport support = new PlanExerciseSupport(new PlanCatalogue(exercises));

    /** What the web layer produces from a body carrying nothing but an exercise id. */
    private static final ExerciseTargets NOTHING_REQUESTED = new ExerciseTargets(
            null, null, null, null, null, null, null, false, SetTechnique.NORMAL, null);

    @Test
    @DisplayName("A weights exercise starts at ten repetitions, no weight, ninety seconds of rest")
    void weightRepsTakesTheDocumentedDefaults() {
        ExerciseTargets targets = resolve(MeasurementType.WEIGHT_REPS, ExerciseCharacter.ISOLATION);

        assertThat(targets.reps()).isNotNull();
        assertThat(targets.reps().min()).isEqualTo(10);
        assertThat(targets.reps().max()).isEqualTo(10);
        assertThat(targets.restSec()).isEqualTo(90);
        assertThat(targets.plannedTechnique()).isEqualTo(SetTechnique.NORMAL);
        // §5.8 fills weight from history and leaves it empty when there is none.
        assertThat(targets.weightKg()).isNull();
        assertThat(targets.durationSec()).isNull();
        assertThat(targets.distanceM()).isNull();
    }

    @Test
    @DisplayName("A compound movement rests for a hundred and twenty seconds, an isolation one ninety")
    void restFollowsTheCharacterOfTheExercise() {
        assertThat(resolve(MeasurementType.WEIGHT_REPS, ExerciseCharacter.COMPOUND).restSec())
                .isEqualTo(120);
        assertThat(resolve(MeasurementType.WEIGHT_REPS, ExerciseCharacter.ISOLATION).restSec())
                .isEqualTo(90);
    }

    @Test
    @DisplayName("An exercise whose character the catalogue never recorded takes the shorter rest")
    void unknownCharacterTakesTheShorterRest() {
        assertThat(resolve(MeasurementType.WEIGHT_REPS, null).restSec()).isEqualTo(90);
    }

    @Test
    @DisplayName("A bodyweight exercise gets repetitions but no weight")
    void repsOnlyTakesRepetitions() {
        ExerciseTargets targets = resolve(MeasurementType.REPS_ONLY, ExerciseCharacter.COMPOUND);

        assertThat(targets.reps()).isNotNull();
        assertThat(targets.reps().min()).isEqualTo(10);
        assertThat(targets.weightKg()).isNull();
        assertThat(targets.durationSec()).isNull();
    }

    @Test
    @DisplayName("A timed exercise gets a duration and no repetitions")
    void timeTakesADuration() {
        ExerciseTargets targets = resolve(MeasurementType.TIME, ExerciseCharacter.ISOLATION);

        assertThat(targets.durationSec()).isEqualTo(60);
        assertThat(targets.reps()).isNull();
        assertThat(targets.weightKg()).isNull();
        assertThat(targets.restSec()).isEqualTo(90);
    }

    @Test
    @DisplayName("A distance exercise gets a duration; distance stays empty, as §5.8 never names one")
    void distanceTimeTakesADuration() {
        ExerciseTargets targets = resolve(MeasurementType.DISTANCE_TIME, ExerciseCharacter.COMPOUND);

        assertThat(targets.durationSec()).isEqualTo(60);
        assertThat(targets.reps()).isNull();
        assertThat(targets.distanceM()).isNull();
    }

    @Test
    @DisplayName("What the request did supply survives the defaults")
    void suppliedValuesAreNotOverwritten() {
        ExerciseTargets requested = new ExerciseTargets(
                com.fitness.plan.internal.domain.RepRange.exactly(5), null, null, null, null, null,
                30, false, SetTechnique.NORMAL, null);

        ExerciseTargets targets =
                resolve(MeasurementType.WEIGHT_REPS, ExerciseCharacter.COMPOUND, requested);

        assertThat(targets.reps().min()).isEqualTo(5);
        assertThat(targets.restSec()).isEqualTo(30);
    }

    /**
     * A request that names a repetition count but no rest interval gets the rest interval and keeps
     * its repetitions. All-or-nothing defaulting would have given it neither.
     */
    @Test
    @DisplayName("Defaults are substituted field by field, not all or nothing")
    void defaultsAreSubstitutedPerField() {
        ExerciseTargets requested = new ExerciseTargets(
                com.fitness.plan.internal.domain.RepRange.exactly(8), null, null, null, null, null,
                null, false, SetTechnique.NORMAL, null);

        ExerciseTargets targets =
                resolve(MeasurementType.WEIGHT_REPS, ExerciseCharacter.COMPOUND, requested);

        assertThat(targets.reps().min()).isEqualTo(8);
        assertThat(targets.restSec()).isEqualTo(120);
    }

    private ExerciseTargets resolve(
            MeasurementType measurementType, @Nullable ExerciseCharacter character) {
        return resolve(measurementType, character, NOTHING_REQUESTED);
    }

    private ExerciseTargets resolve(
            MeasurementType measurementType,
            @Nullable ExerciseCharacter character,
            ExerciseTargets requested) {
        when(exercises.isUsableBy(eq(EXERCISE_ID), any())).thenReturn(true);
        when(exercises.findById(EXERCISE_ID)).thenReturn(Optional.of(new ExerciseSummary(
                EXERCISE_ID, "Exercise", "Chest", measurementType, character, null, false)));

        return support.resolve(EXERCISE_ID, requested, List.of(), OWNER_ID).targets();
    }
}
