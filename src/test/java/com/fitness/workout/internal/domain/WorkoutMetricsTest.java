package com.fitness.workout.internal.domain;

import static com.fitness.workout.internal.domain.WorkoutFixtures.BENCH_PRESS;
import static com.fitness.workout.internal.domain.WorkoutFixtures.FLYES;
import static com.fitness.workout.internal.domain.WorkoutFixtures.IDENTIFIERS;
import static com.fitness.workout.internal.domain.WorkoutFixtures.NOW;
import static com.fitness.workout.internal.domain.WorkoutFixtures.PLANK;
import static com.fitness.workout.internal.domain.WorkoutFixtures.PULL_UPS;
import static com.fitness.workout.internal.domain.WorkoutFixtures.freeSession;
import static com.fitness.workout.internal.domain.WorkoutFixtures.identities;
import static com.fitness.workout.internal.domain.WorkoutFixtures.session;
import static com.fitness.workout.internal.domain.WorkoutFixtures.single;
import static com.fitness.workout.internal.domain.WorkoutFixtures.step;
import static com.fitness.workout.internal.domain.WorkoutFixtures.warmUpSet;
import static com.fitness.workout.internal.domain.WorkoutFixtures.workingSet;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** docs/08 §8.1–8.3, computed once on finish and stored beside the session. */
class WorkoutMetricsTest {

    @Test
    void aDropsetIsOneSetWhoseTonnageAndRepetitionsSumEveryStep() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS, WorkoutFixtures.set(
                        1, SetPurpose.WORKING, SetTechnique.DROPSET,
                        step("100.00", 8), step("80.00", 6), step("60.00", 5)))),
                identities(), IDENTIFIERS, NOW);

        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        WorkoutExercise exercise = session.blocks().getFirst().exercises().getFirst();
        assertThat(exercise.sets()).hasSize(1);
        WorkoutSet dropset = exercise.sets().getFirst();
        // docs/08 §8.4: 100×8 + 80×6 + 60×5 = 1580 kg and 19 repetitions, in a single set.
        assertThat(dropset.getTonnageKg()).isEqualByComparingTo("1580");
        assertThat(dropset.getTotalReps()).isEqualTo(19);
        assertThat(exercise.getWorkingSets()).isEqualTo(1);
        assertThat(session.getTotalTonnageKg()).isEqualByComparingTo("1580");
        assertThat(session.getTotalReps()).isEqualTo(19);
        assertThat(session.getTotalSets()).isEqualTo(1);
    }

    @Test
    void warmUpSetsEnterNoMetricAtAll() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(single(BENCH_PRESS,
                        warmUpSet(1, step("40.00", 12)),
                        workingSet(2, step("80.00", 10)),
                        workingSet(3, step("80.00", 8)))),
                identities(), IDENTIFIERS, NOW);

        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        WorkoutExercise exercise = session.blocks().getFirst().exercises().getFirst();
        assertThat(exercise.getTonnageKg()).isEqualByComparingTo("1440");
        assertThat(exercise.getReps()).isEqualTo(18);
        assertThat(exercise.getWorkingSets()).isEqualTo(2);
        assertThat(session.getTotalSets()).isEqualTo(2);
    }

    @Test
    void tonnageIsNullRatherThanZeroWhenItDoesNotApply() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(
                        new RecordedBlock(BlockType.SINGLE, 1, 60, List.of(new RecordedExercise(
                                PULL_UPS, null, false,
                                List.of(WorkoutFixtures.set(
                                        1, SetPurpose.WORKING, SetTechnique.NORMAL,
                                        new RecordedStep(null, 12, null, null)))))),
                        new RecordedBlock(BlockType.SINGLE, 1, 60, List.of(new RecordedExercise(
                                PLANK, null, false,
                                List.of(WorkoutFixtures.set(
                                        1, SetPurpose.WORKING, SetTechnique.NORMAL,
                                        new RecordedStep(null, null, 60, null))))))),
                identities(), IDENTIFIERS, NOW);

        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        WorkoutExercise pullUps = session.blocks().getFirst().exercises().getFirst();
        WorkoutExercise plank = session.blocks().getLast().exercises().getFirst();
        assertThat(pullUps.getTonnageKg()).as("bodyweight reps have no tonnage").isNull();
        assertThat(pullUps.getReps()).isEqualTo(12);
        assertThat(plank.getTonnageKg()).as("a timed hold has no tonnage").isNull();
        assertThat(plank.getReps()).as("a timed hold has no repetitions").isNull();
        assertThat(session.getTotalTonnageKg()).as("null, never zero").isNull();
        assertThat(session.getTotalReps()).isEqualTo(12);
        assertThat(session.getTotalSets()).isEqualTo(2);
    }

    @Test
    void aSupersetCountsRoundsForTheBlockAndSetsForEachExercise() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(new RecordedBlock(BlockType.SUPERSET, 3, 120, List.of(
                        new RecordedExercise(BENCH_PRESS, null, false, List.of(
                                workingSet(1, step("80.00", 10)),
                                workingSet(2, step("80.00", 9)),
                                workingSet(3, step("80.00", 8)))),
                        new RecordedExercise(FLYES, null, false, List.of(
                                workingSet(1, step("16.00", 12)),
                                workingSet(2, step("16.00", 10)),
                                workingSet(3, step("16.00", 10))))))),
                identities(), IDENTIFIERS, NOW);

        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        WorkoutBlock block = session.blocks().getFirst();
        // docs/08 §8.3: three block sets, three sets for each exercise, six in the session counter.
        assertThat(block.getCompletedRounds()).isEqualTo(3);
        assertThat(block.exercises().getFirst().getWorkingSets()).isEqualTo(3);
        assertThat(block.exercises().getLast().getWorkingSets()).isEqualTo(3);
        assertThat(session.getTotalSets()).isEqualTo(6);
    }

    @Test
    void aSetCopiedFromThePlanButNeverPerformedCountsForNothing() {
        WorkoutSession session = freeSession();
        session.replaceContents(
                session(new RecordedBlock(BlockType.SINGLE, 3, 120, List.of(
                        new RecordedExercise(BENCH_PRESS, null, false, List.of(
                                workingSet(1, step("80.00", 10)),
                                new RecordedSet(
                                        2, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                                        null, null, null, new BigDecimal("80.00"), 10, List.of())))))),
                identities(), IDENTIFIERS, NOW);

        session.finish(NOW.plus(Duration.ofHours(1)), NOW);

        WorkoutExercise exercise = session.blocks().getFirst().exercises().getFirst();
        assertThat(exercise.sets()).hasSize(2);
        assertThat(exercise.sets().getLast().performed()).isFalse();
        assertThat(exercise.getWorkingSets()).isEqualTo(1);
        assertThat(exercise.getTonnageKg()).isEqualByComparingTo("800");
    }

    @Test
    void theSessionDateFollowsTheTimezoneThePersonWasStandingIn() {
        // 23:50 in Kyiv on the second of January, which is 21:50 UTC.
        WorkoutSession session = WorkoutSession.startFree(
                java.util.UUID.randomUUID(), WorkoutFixtures.USER, "Late one",
                java.time.Instant.parse("2026-01-02T21:50:00Z"), WorkoutFixtures.KYIV, NOW);

        assertThat(session.getWorkoutDate()).isEqualTo(java.time.LocalDate.of(2026, 1, 2));
        assertThat(session.getUserTimezone()).isEqualTo("Europe/Kyiv");
    }
}
