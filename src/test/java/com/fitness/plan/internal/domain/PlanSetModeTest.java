package com.fitness.plan.internal.domain;

import static com.fitness.plan.internal.domain.PlanFixtures.BENCH_PRESS;
import static com.fitness.plan.internal.domain.PlanFixtures.IDENTIFIERS;
import static com.fitness.plan.internal.domain.PlanFixtures.catalogue;
import static com.fitness.plan.internal.domain.PlanFixtures.day;
import static com.fitness.plan.internal.domain.PlanFixtures.plan;
import static com.fitness.plan.internal.domain.PlanFixtures.single;
import static com.fitness.plan.internal.domain.PlanFixtures.targets;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.api.PlanBlockSnapshot;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanExerciseSnapshot;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** docs/05 §5.6: two ways of specifying sets, one way of reading them. */
class PlanSetModeTest {

    @Test
    void simpleToDetailedProducesExactlyRoundsIdenticalSets() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();

        ModeSwitchOutcome outcome = exercise.switchToDetailedMode(block.getRounds(), IDENTIFIERS);

        assertThat(outcome).isEqualTo(new ModeSwitchOutcome.SwitchedToDetailed(3));
        assertThat(exercise.isDetailedMode()).isTrue();
        assertThat(exercise.sets()).hasSize(block.getRounds());
        PlanSet first = exercise.sets().getFirst();
        assertThat(exercise.sets()).allSatisfy(set -> assertThat(set.hasSameContentAs(first)).isTrue());
        assertThat(first.steps()).singleElement().satisfies(step -> {
            assertThat(step.getWeightKg()).isEqualByComparingTo("80.00");
            assertThat(step.getReps()).isEqualTo(10);
        });
    }

    @Test
    void detailedToSimpleWithDifferingSetsIsRejectedAndChangesNothing() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();
        block.replaceSets(exercise, List.of(
                workingSet(new BigDecimal("80.00"), 10),
                workingSet(new BigDecimal("85.00"), 8),
                workingSet(new BigDecimal("85.00"), 8)), IDENTIFIERS);

        ModeSwitchOutcome outcome = exercise.switchToSimpleMode();

        assertThat(outcome).isEqualTo(new ModeSwitchOutcome.SetsDiffer(1));
        assertThat(exercise.isDetailedMode()).isTrue();
        assertThat(exercise.sets()).hasSize(3);
    }

    @Test
    void detailedToSimpleWithIdenticalSetsSucceedsAndRemovesTheRows() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();
        block.replaceSets(exercise, List.of(
                workingSet(new BigDecimal("85.00"), 8),
                workingSet(new BigDecimal("85.00"), 8)), IDENTIFIERS);

        ModeSwitchOutcome outcome = exercise.switchToSimpleMode();

        assertThat(outcome).isEqualTo(new ModeSwitchOutcome.SwitchedToSimple());
        assertThat(exercise.isDetailedMode()).isFalse();
        assertThat(exercise.sets()).isEmpty();
        assertThat(exercise.getTargetWeightKg()).isEqualByComparingTo("85.00");
        assertThat(exercise.getTargetRepsMin()).isEqualTo(8);
        assertThat(block.getRounds()).isEqualTo(2);
    }

    @Test
    void aRoundTripThroughDetailedModeKeepsARepetitionRangeIntact() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();
        exercise.retarget(targets(new RepRange(8, 10), new BigDecimal("80.00"), SetTechnique.NORMAL));

        exercise.switchToDetailedMode(block.getRounds(), IDENTIFIERS);
        assertThat(exercise.switchToSimpleMode()).isEqualTo(new ModeSwitchOutcome.SwitchedToSimple());

        assertThat(exercise.getTargetRepsMin()).isEqualTo(8);
        assertThat(exercise.getTargetRepsMax()).isEqualTo(10);
        assertThat(exercise.getTargetWeightKg()).isEqualByComparingTo("80.00");
    }

    @Test
    void warmUpSetsCannotBeCollapsedIntoSimpleMode() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();
        block.replaceSets(exercise, List.of(
                new PlannedSet(SetPurpose.WARMUP, SetTechnique.NORMAL, false, false, false,
                        List.of(new PlannedStep(new BigDecimal("40.00"), 12, null, null))),
                new PlannedSet(SetPurpose.WARMUP, SetTechnique.NORMAL, false, false, false,
                        List.of(new PlannedStep(new BigDecimal("40.00"), 12, null, null)))),
                IDENTIFIERS);

        assertThat(exercise.switchToSimpleMode())
                .isInstanceOf(ModeSwitchOutcome.NotExpressibleInSimpleMode.class);
        assertThat(exercise.isDetailedMode()).isTrue();
    }

    @Test
    void theSnapshotExpandsSimpleModeIntoConcreteSets() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        block.exercises().getFirst().retarget(
                targets(new RepRange(8, 10), new BigDecimal("80.00"), SetTechnique.DROPSET));

        PlanDaySnapshot snapshot = PlanTreeMapper.toSnapshot(day, catalogue());

        PlanBlockSnapshot blockSnapshot = snapshot.blocks().getFirst();
        PlanExerciseSnapshot exercise = blockSnapshot.exercises().getFirst();
        assertThat(exercise.sets()).hasSize(3);
        assertThat(exercise.sets()).extracting(PlanSetSnapshot::orderIndex).containsExactly(0, 1, 2);
        assertThat(exercise.sets()).allSatisfy(set -> {
            assertThat(set.purpose()).isEqualTo(SetPurpose.WORKING);
            assertThat(set.steps()).singleElement().satisfies(step -> {
                assertThat(step.weightKg()).isEqualByComparingTo("80.00");
                assertThat(step.repsMin()).isEqualTo(8);
                assertThat(step.repsMax()).isEqualTo(10);
            });
        });
        // docs/05 §5.6: the planned technique describes what the trainer expects of the last set.
        assertThat(exercise.sets().get(0).technique()).isEqualTo(SetTechnique.NORMAL);
        assertThat(exercise.sets().get(1).technique()).isEqualTo(SetTechnique.NORMAL);
        assertThat(exercise.sets().getLast().technique()).isEqualTo(SetTechnique.DROPSET);
    }

    @Test
    void theSnapshotReportsStoredSetsWhenDetailedModeIsOn() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        PlanBlockExercise exercise = block.exercises().getFirst();
        block.replaceSets(exercise, List.of(
                new PlannedSet(SetPurpose.WARMUP, SetTechnique.NORMAL, false, false, false,
                        List.of(new PlannedStep(new BigDecimal("40.00"), 12, null, null))),
                new PlannedSet(SetPurpose.WORKING, SetTechnique.DROPSET, true, false, false, List.of(
                        new PlannedStep(new BigDecimal("100.00"), 8, null, null),
                        new PlannedStep(new BigDecimal("80.00"), 6, null, null),
                        new PlannedStep(new BigDecimal("60.00"), 5, null, null)))),
                IDENTIFIERS);

        PlanDaySnapshot snapshot = PlanTreeMapper.toSnapshot(day, catalogue());

        List<PlanSetSnapshot> sets = snapshot.blocks().getFirst().exercises().getFirst().sets();
        assertThat(sets).hasSize(2);
        assertThat(sets.getFirst().purpose()).isEqualTo(SetPurpose.WARMUP);
        assertThat(sets.getLast().technique()).isEqualTo(SetTechnique.DROPSET);
        assertThat(sets.getLast().toFailure()).isTrue();
        assertThat(sets.getLast().steps()).hasSize(3);
        assertThat(sets.getLast().steps().getFirst().weightKg()).isEqualByComparingTo("100.00");
    }

    @Test
    void aSingleStepTurnsADropsetIntoAnOrdinarySet() {
        PlannedSet planned = new PlannedSet(
                SetPurpose.WORKING, SetTechnique.DROPSET, false, false, false,
                List.of(new PlannedStep(new BigDecimal("100.00"), 8, null, null)));

        assertThat(planned.technique()).isEqualTo(SetTechnique.NORMAL);
    }

    @Test
    void replacingSetsOfAMultiExerciseBlockMustMatchTheRoundCount() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        block.addExercise(java.util.UUID.randomUUID(), PlanFixtures.FLYES, targets(null));
        PlanBlockExercise exercise = block.exercises().getFirst();

        assertThat(block.replaceSets(exercise, List.of(workingSet(new BigDecimal("80.00"), 10)), IDENTIFIERS))
                .isFalse();
        assertThat(block.replaceSets(exercise, List.of(
                workingSet(new BigDecimal("80.00"), 10),
                workingSet(new BigDecimal("80.00"), 10),
                workingSet(new BigDecimal("80.00"), 10)), IDENTIFIERS))
                .isTrue();
        assertThat(block.getRounds()).isEqualTo(3);
    }

    private static PlannedSet workingSet(BigDecimal weightKg, int reps) {
        return PlannedSet.working(
                SetTechnique.NORMAL, false, List.of(new PlannedStep(weightKg, reps, null, null)));
    }
}
