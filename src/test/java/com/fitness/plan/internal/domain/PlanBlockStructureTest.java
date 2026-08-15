package com.fitness.plan.internal.domain;

import static com.fitness.plan.internal.domain.PlanFixtures.BENCH_PRESS;
import static com.fitness.plan.internal.domain.PlanFixtures.DIPS;
import static com.fitness.plan.internal.domain.PlanFixtures.FLYES;
import static com.fitness.plan.internal.domain.PlanFixtures.IDENTIFIERS;
import static com.fitness.plan.internal.domain.PlanFixtures.ROWS;
import static com.fitness.plan.internal.domain.PlanFixtures.day;
import static com.fitness.plan.internal.domain.PlanFixtures.plan;
import static com.fitness.plan.internal.domain.PlanFixtures.single;
import static com.fitness.plan.internal.domain.PlanFixtures.targets;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.api.BlockType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** docs/06 §6.3: the type of a block follows from how many exercises it holds. */
class PlanBlockStructureTest {

    @Test
    void secondExerciseTurnsASingleBlockIntoASuperset() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);

        block.addExercise(UUID.randomUUID(), FLYES, targets(new BigDecimal("16.00")));

        assertThat(block.getType()).isEqualTo(BlockType.SUPERSET);
        assertThat(block.exercises()).hasSize(2);
    }

    @Test
    void removingDownToOneExerciseTurnsASupersetBackIntoASingleBlock() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock block = single(day, BENCH_PRESS);
        block.addExercise(UUID.randomUUID(), FLYES, targets(new BigDecimal("16.00")));
        block.addExercise(UUID.randomUUID(), DIPS, targets(null));
        assertThat(block.getType()).isEqualTo(BlockType.TRISET);

        block.removeExercise(block.exercises().getLast().getId());
        assertThat(block.getType()).isEqualTo(BlockType.SUPERSET);

        block.removeExercise(block.exercises().getLast().getId());
        assertThat(block.getType()).isEqualTo(BlockType.SINGLE);
    }

    @Test
    void mergingThreeSingleBlocksProducesATrisetInTheRequestedOrder() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock bench = single(day, BENCH_PRESS);
        PlanBlock flyes = single(day, FLYES);
        PlanBlock dips = single(day, DIPS);

        MergeOutcome outcome = day.merge(
                List.of(dips.getId(), bench.getId(), flyes.getId()), null, null, IDENTIFIERS);

        assertThat(outcome).isInstanceOf(MergeOutcome.Merged.class);
        PlanBlock merged = ((MergeOutcome.Merged) outcome).block();
        assertThat(merged.getType()).isEqualTo(BlockType.TRISET);
        assertThat(merged.exercises())
                .extracting(PlanBlockExercise::getExerciseId)
                .containsExactly(DIPS, BENCH_PRESS, FLYES);
        assertThat(day.blocks()).containsExactly(merged);
        assertThat(merged.getOrderIndex()).isZero();
    }

    @Test
    void splittingRestoresSingleBlocksInPlaceAndInOrder() {
        TrainingPlan plan = plan();
        PlanDay day = day(plan, "Chest");
        PlanBlock warmUp = single(day, ROWS);
        PlanBlock bench = single(day, BENCH_PRESS);
        PlanBlock flyes = single(day, FLYES);
        PlanBlock merged = ((MergeOutcome.Merged) day.merge(
                List.of(bench.getId(), flyes.getId()), null, null, IDENTIFIERS)).block();
        assertThat(day.blocks()).containsExactly(warmUp, merged);

        SplitOutcome outcome = day.split(merged, IDENTIFIERS);

        assertThat(outcome).isInstanceOf(SplitOutcome.Split.class);
        List<PlanBlock> singles = ((SplitOutcome.Split) outcome).blocks();
        assertThat(singles).hasSize(2).allMatch(block -> block.getType() == BlockType.SINGLE);
        assertThat(singles)
                .extracting(block -> block.exercises().getFirst().getExerciseId())
                .containsExactly(BENCH_PRESS, FLYES);
        assertThat(day.blocks()).containsExactly(warmUp, singles.get(0), singles.get(1));
        assertThat(day.blocks()).extracting(PlanBlock::getOrderIndex).containsExactly(0, 1, 2);
    }

    @Test
    void mergingBlocksFromDifferentDaysIsRejected() {
        TrainingPlan plan = plan();
        PlanDay chest = day(plan, "Chest");
        PlanDay legs = day(plan, "Legs");
        PlanBlock bench = single(chest, BENCH_PRESS);
        PlanBlock elsewhere = single(legs, ROWS);

        MergeOutcome outcome = chest.merge(
                List.of(bench.getId(), elsewhere.getId()), null, null, IDENTIFIERS);

        assertThat(outcome).isEqualTo(new MergeOutcome.UnknownBlock(elsewhere.getId()));
        assertThat(chest.blocks()).containsExactly(bench);
        assertThat(legs.blocks()).containsExactly(elsewhere);
    }

    @Test
    void mergingThatWouldDuplicateAnExerciseIsRejected() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock first = single(day, BENCH_PRESS);
        PlanBlock second = single(day, BENCH_PRESS);

        MergeOutcome outcome = day.merge(
                List.of(first.getId(), second.getId()), null, null, IDENTIFIERS);

        assertThat(outcome).isEqualTo(new MergeOutcome.DuplicateExercise(BENCH_PRESS));
        assertThat(day.blocks()).containsExactly(first, second);
    }

    @Test
    void mergingASupersetIsRejectedUntilItIsSplit() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock bench = single(day, BENCH_PRESS);
        bench.addExercise(UUID.randomUUID(), FLYES, targets(null));
        PlanBlock dips = single(day, DIPS);

        MergeOutcome outcome = day.merge(List.of(bench.getId(), dips.getId()), null, null, IDENTIFIERS);

        assertThat(outcome).isEqualTo(new MergeOutcome.NotASingleBlock(bench.getId(), BlockType.SUPERSET));
    }

    @Test
    void aSingleBlockCannotBeSplit() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock bench = single(day, BENCH_PRESS);

        assertThat(day.split(bench, IDENTIFIERS))
                .isEqualTo(new SplitOutcome.NotSplittable(BlockType.SINGLE));
    }

    @Test
    void removingTheLastExerciseOfABlockRemovesTheBlockToo() {
        PlanDay day = day(plan(), "Chest");
        PlanBlock bench = single(day, BENCH_PRESS);
        PlanBlock flyes = single(day, FLYES);

        day.removeExercise(bench.exercises().getFirst().getId());

        assertThat(day.blocks()).containsExactly(flyes);
        assertThat(flyes.getOrderIndex()).isZero();
    }

    @Test
    void aRestBetweenStationsMakesAMultiExerciseBlockACircuit() {
        PlanDay day = day(plan(), "Conditioning");
        PlanBlock block = single(day, BENCH_PRESS);
        block.addExercise(UUID.randomUUID(), FLYES, targets(null));

        block.configure(null, null, 15, null, IDENTIFIERS);
        assertThat(block.getType()).isEqualTo(BlockType.CIRCUIT);
        assertThat(block.getRestInsideRoundSec()).isEqualTo(15);

        block.configure(null, null, 0, null, IDENTIFIERS);
        assertThat(block.getType()).isEqualTo(BlockType.SUPERSET);
        assertThat(block.getRestInsideRoundSec()).isZero();
    }
}
