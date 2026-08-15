package com.fitness.plan.internal.domain;

import static com.fitness.plan.internal.domain.PlanFixtures.BENCH_PRESS;
import static com.fitness.plan.internal.domain.PlanFixtures.DIPS;
import static com.fitness.plan.internal.domain.PlanFixtures.FLYES;
import static com.fitness.plan.internal.domain.PlanFixtures.IDENTIFIERS;
import static com.fitness.plan.internal.domain.PlanFixtures.NOW;
import static com.fitness.plan.internal.domain.PlanFixtures.ROWS;
import static com.fitness.plan.internal.domain.PlanFixtures.day;
import static com.fitness.plan.internal.domain.PlanFixtures.plan;
import static com.fitness.plan.internal.domain.PlanFixtures.single;
import static com.fitness.plan.internal.domain.PlanFixtures.targets;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Order integrity is the commonest source of quiet bugs in a nested builder, so every structural
 * operation is checked to leave {@code order_index} contiguous from zero across all four levels.
 */
class PlanOrderingTest {

    @Test
    void everyStructuralOperationLeavesOrderIndexContiguousFromZero() {
        TrainingPlan plan = plan();
        PlanDay chest = day(plan, "Chest");
        PlanDay legs = day(plan, "Legs");
        PlanDay back = day(plan, "Back");
        PlanBlock bench = single(chest, BENCH_PRESS);
        PlanBlock flyes = single(chest, FLYES);
        PlanBlock dips = single(chest, DIPS);
        bench.addExercise(UUID.randomUUID(), ROWS, targets(null));
        bench.exercises().getFirst().switchToDetailedMode(bench.getRounds(), IDENTIFIERS);
        assertContiguous(plan);

        plan.reorderDays(List.of(back.getId(), chest.getId(), legs.getId()), NOW);
        assertContiguous(plan);

        chest.reorderBlocks(List.of(dips.getId(), bench.getId(), flyes.getId()));
        assertContiguous(plan);

        bench.reorderExercises(List.of(bench.exercises().getLast().getId(), bench.exercises().getFirst().getId()));
        assertContiguous(plan);

        PlanBlock merged = ((MergeOutcome.Merged) chest.merge(
                List.of(dips.getId(), flyes.getId()), null, null, IDENTIFIERS)).block();
        assertContiguous(plan);

        chest.split(merged, IDENTIFIERS);
        assertContiguous(plan);

        chest.removeExercise(bench.exercises().getFirst().getId());
        assertContiguous(plan);

        chest.removeBlock(chest.blocks().getFirst().getId());
        assertContiguous(plan);

        plan.removeDay(legs.getId(), NOW);
        assertContiguous(plan);

        plan.duplicateDay(chest.getId(), IDENTIFIERS, NOW);
        assertContiguous(plan);
    }

    @Test
    void aReorderRequestThatIsNotExactlyTheCurrentChildrenIsRejected() {
        TrainingPlan plan = plan();
        PlanDay chest = day(plan, "Chest");
        PlanDay legs = day(plan, "Legs");

        assertThat(plan.reorderDays(List.of(chest.getId()), NOW)).isFalse();
        assertThat(plan.reorderDays(List.of(chest.getId(), chest.getId()), NOW)).isFalse();
        assertThat(plan.reorderDays(List.of(chest.getId(), UUID.randomUUID()), NOW)).isFalse();
        assertThat(plan.days()).containsExactly(chest, legs);

        assertThat(plan.reorderDays(List.of(legs.getId(), chest.getId()), NOW)).isTrue();
        assertThat(plan.days()).containsExactly(legs, chest);
    }

    @Test
    void reorderingIsIdempotent() {
        TrainingPlan plan = plan();
        PlanDay chest = day(plan, "Chest");
        PlanDay legs = day(plan, "Legs");
        List<UUID> order = List.of(legs.getId(), chest.getId());

        plan.reorderDays(order, NOW);
        plan.reorderDays(order, NOW);

        assertThat(plan.days()).containsExactly(legs, chest);
        assertContiguous(plan);
    }

    private static void assertContiguous(TrainingPlan plan) {
        assertIndexes("days", plan.days().stream().map(PlanDay::getOrderIndex).toList());
        for (PlanDay day : plan.days()) {
            assertIndexes("blocks of " + day.getName(),
                    day.blocks().stream().map(PlanBlock::getOrderIndex).toList());
            for (PlanBlock block : day.blocks()) {
                assertThat(block.exercises()).as("no empty block survives").isNotEmpty();
                assertIndexes("exercises of block " + block.getId(),
                        block.exercises().stream().map(PlanBlockExercise::getOrderIndex).toList());
                for (PlanBlockExercise exercise : block.exercises()) {
                    assertIndexes("sets of exercise " + exercise.getId(),
                            exercise.sets().stream().map(PlanSet::getOrderIndex).toList());
                    for (PlanSet set : exercise.sets()) {
                        assertIndexes("steps of set " + set.getId(),
                                set.steps().stream().map(PlanSetStep::getOrderIndex).toList());
                    }
                }
            }
        }
    }

    private static void assertIndexes(String description, List<Integer> indexes) {
        List<Integer> expected = new ArrayList<>(indexes.size());
        for (int index = 0; index < indexes.size(); index++) {
            expected.add(index);
        }
        assertThat(indexes).as(description).containsExactlyElementsOf(expected);
    }
}
