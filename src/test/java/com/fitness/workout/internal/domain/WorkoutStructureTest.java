package com.fitness.workout.internal.domain;

import static com.fitness.workout.internal.domain.WorkoutFixtures.BENCH_PRESS;
import static com.fitness.workout.internal.domain.WorkoutFixtures.FLYES;
import static com.fitness.workout.internal.domain.WorkoutFixtures.IDENTIFIERS;
import static com.fitness.workout.internal.domain.WorkoutFixtures.NOW;
import static com.fitness.workout.internal.domain.WorkoutFixtures.freeSession;
import static com.fitness.workout.internal.domain.WorkoutFixtures.identities;
import static com.fitness.workout.internal.domain.WorkoutFixtures.session;
import static com.fitness.workout.internal.domain.WorkoutFixtures.single;
import static com.fitness.workout.internal.domain.WorkoutFixtures.step;
import static com.fitness.workout.internal.domain.WorkoutFixtures.workingSet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.WorkoutStatus;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** docs/06 §6.5, validated at ingestion because the client may have been offline for hours. */
class WorkoutStructureTest {

    @Test
    void aDropsetWhoseWeightsDoNotFallIsRejected() {
        assertThatThrownBy(() -> WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.DROPSET,
                step("80.00", 8), step("100.00", 6)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lighter");
    }

    @Test
    void aRestPauseWithDifferingWeightsIsRejected() {
        assertThatThrownBy(() -> WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.REST_PAUSE,
                step("90.00", 6), step("80.00", 3)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("same weight");

        assertThatCode(() -> WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.REST_PAUSE,
                step("90.00", 6), step("90.00", 3), step("90.00", 2)))
                .doesNotThrowAnyException();
    }

    @Test
    void reducingAMultiStepSetToOneStepMakesItOrdinary() {
        RecordedSet set = WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.DROPSET, step("100.00", 8));

        assertThat(set.technique()).isEqualTo(SetTechnique.NORMAL);
    }

    @Test
    void anOrdinarySetCannotCarryMoreThanOneStep() {
        assertThatThrownBy(() -> WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.NORMAL, step("80.00", 8), step("70.00", 6)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactly one step");
    }

    @Test
    void theSameExerciseCannotAppearTwiceInOneBlock() {
        assertThatThrownBy(() -> new RecordedBlock(BlockType.SUPERSET, 3, 120, List.of(
                new RecordedExercise(BENCH_PRESS, null, false, List.of()),
                new RecordedExercise(BENCH_PRESS, null, false, List.of()))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void aFreeSessionWorksFromEndToEndWithNoPlanBehindIt() {
        WorkoutSession session = freeSession();
        assertThat(session.getPlanId()).isNull();
        assertThat(session.getPlanDayId()).isNull();

        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);
        session.finish(NOW.plus(Duration.ofMinutes(45)), NOW);

        assertThat(session.getStatus()).isEqualTo(WorkoutStatus.COMPLETED);
        assertThat(session.getTotalTonnageKg()).isEqualByComparingTo("800");
        assertThat(session.getDurationSec()).isEqualTo(45 * 60);
    }

    /**
     * docs/07 §7.4: substituting an exercise keeps what was already done against the original and
     * starts a second entry. History is not rewritten inside a session either.
     */
    @Test
    void substitutingAnExerciseKeepsTheSetsAlreadyRecorded() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);

        session.replaceContents(
                session(new RecordedBlock(BlockType.SUPERSET, 2, 120, List.of(
                        new RecordedExercise(BENCH_PRESS, "shoulder started aching", false,
                                List.of(workingSet(1, step("80.00", 10)))),
                        new RecordedExercise(FLYES, "swapped in", false,
                                List.of(workingSet(2, step("16.00", 12))))))),
                identities(), IDENTIFIERS, NOW);
        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        List<WorkoutExercise> exercises = session.blocks().getFirst().exercises();
        assertThat(exercises).hasSize(2);
        assertThat(exercises.getFirst().getExerciseId()).isEqualTo(BENCH_PRESS);
        assertThat(exercises.getFirst().sets()).hasSize(1);
        assertThat(exercises.getFirst().getTonnageKg()).isEqualByComparingTo("800");
        assertThat(exercises.getLast().getExerciseId()).isEqualTo(FLYES);
        assertThat(exercises.getLast().getTonnageKg()).isEqualByComparingTo("192");
    }

    @Test
    void aSessionThatIsOverCanNeverBeChangedAgain() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);
        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        assertThatThrownBy(() -> session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("200.00", 10)))),
                identities(), IDENTIFIERS, NOW))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> session.finish(NOW, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(session.getTotalTonnageKg()).isEqualByComparingTo("800");
    }

    @Test
    void aSessionRunningLongerThanTwelveHoursIsAbandonedAndKeepsItsSets() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);

        assertThat(session.abandonedBy(NOW.plus(Duration.ofHours(11)))).isFalse();
        assertThat(session.abandonedBy(NOW.plus(Duration.ofHours(13)))).isTrue();

        session.abandon(NOW.plus(Duration.ofHours(13)));

        assertThat(session.getStatus()).isEqualTo(WorkoutStatus.ABANDONED);
        assertThat(session.getFinishedAt()).isEqualTo(NOW.plus(WorkoutLimits.ABANDON_AFTER));
        assertThat(session.blocks().getFirst().exercises().getFirst().sets()).hasSize(1);
        assertThat(session.getTotalTonnageKg()).isEqualByComparingTo("800");
        assertThat(session.getTotalSets()).isEqualTo(1);
    }

    @Test
    void anIdentityIsFrozenTheFirstTimeASessionMentionsAnExercise() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);

        assertThat(session.frozenIdentities())
                .containsEntry(BENCH_PRESS, new ExerciseIdentity(
                        "Bench press", com.fitness.exercise.api.MeasurementType.WEIGHT_REPS));

        // A catalogue rename after the fact must not travel backwards: the frozen identity wins.
        // The identities are read before the rebuild starts, exactly as the ingestion service does.
        java.util.Map<UUID, ExerciseIdentity> frozen = session.frozenIdentities();
        ExerciseIdentity.Resolver preferringFrozen = exerciseId -> frozen.getOrDefault(
                exerciseId,
                new ExerciseIdentity(
                        "Renamed in the catalogue", com.fitness.exercise.api.MeasurementType.WEIGHT_REPS));
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                preferringFrozen, IDENTIFIERS, NOW);

        assertThat(session.blocks().getFirst().exercises().getFirst().getExerciseName())
                .isEqualTo("Bench press");
    }

    @Test
    void aCancelledSessionKeepsItsRowSoThatItCannotBeResurrected() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, workingSet(1, step("80.00", 10)))),
                identities(), IDENTIFIERS, NOW);

        session.cancel(NOW.plus(Duration.ofMinutes(5)));

        assertThat(session.getStatus()).isEqualTo(WorkoutStatus.CANCELLED);
        assertThat(session.getStatus().visible()).isFalse();
        assertThat(session.getStatus().sealed()).isTrue();
        assertThat(session.blocks()).isEmpty();
        assertThatThrownBy(() -> session.replaceContents(
                session(single(FLYES, workingSet(1, step("16.00", 12)))),
                identities(), IDENTIFIERS, NOW))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aStepMustMatchTheMeasurementTypeOfItsExercise() {
        RecordedSet weighted = WorkoutFixtures.set(
                1, SetPurpose.WORKING, SetTechnique.NORMAL, step("80.00", 10));

        assertThatThrownBy(() -> weighted.requireCompatibleWith(
                com.fitness.exercise.api.MeasurementType.TIME))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weightKg");
        assertThatCode(() -> weighted.requireCompatibleWith(
                com.fitness.exercise.api.MeasurementType.WEIGHT_REPS))
                .doesNotThrowAnyException();
    }

    @Test
    void aSkippedExerciseCarriesNoSets() {
        assertThatThrownBy(() -> new RecordedExercise(
                BENCH_PRESS, null, true, List.of(workingSet(1, step("80.00", 10)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("skipped");

        assertThatCode(() -> new RecordedExercise(UUID.randomUUID(), null, true, List.of()))
                .doesNotThrowAnyException();
    }
}
