package com.fitness.plan.internal.domain;

import static com.fitness.plan.internal.domain.PlanFixtures.BENCH_PRESS;
import static com.fitness.plan.internal.domain.PlanFixtures.CLIENT;
import static com.fitness.plan.internal.domain.PlanFixtures.FLYES;
import static com.fitness.plan.internal.domain.PlanFixtures.IDENTIFIERS;
import static com.fitness.plan.internal.domain.PlanFixtures.NOW;
import static com.fitness.plan.internal.domain.PlanFixtures.TRAINER;
import static com.fitness.plan.internal.domain.PlanFixtures.day;
import static com.fitness.plan.internal.domain.PlanFixtures.single;
import static com.fitness.plan.internal.domain.PlanFixtures.targets;
import static com.fitness.plan.internal.domain.PlanFixtures.template;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * docs/05 §5.3: applying a template creates a fully independent copy. A link would mean a trainer
 * tidying up a template silently rewrote the programme of every client it had been applied to.
 */
class PlanCopyTest {

    @Test
    void editingATemplateLeavesAnAlreadyAppliedProgrammeUntouched() {
        TrainingPlan template = templateWithContent();
        TrainingPlan applied = apply(template);
        String originalDayName = applied.days().getFirst().getName();
        BigDecimal originalWeight = firstExercise(applied).getTargetWeightKg();

        template.days().getFirst().rename("Rewritten by the trainer", "new note");
        firstExercise(template).retarget(targets(new BigDecimal("200.00")));
        template.days().getFirst().addSingleBlock(
                UUID.randomUUID(), UUID.randomUUID(), PlanFixtures.DIPS, targets(null), 4, 60);

        assertThat(applied.days().getFirst().getName()).isEqualTo(originalDayName);
        assertThat(firstExercise(applied).getTargetWeightKg()).isEqualByComparingTo(originalWeight);
        assertThat(applied.days().getFirst().blocks()).hasSize(1);
    }

    @Test
    void everyIdentifierInACopyDiffersFromTheSourceDownToSteps() {
        TrainingPlan template = templateWithContent();

        TrainingPlan applied = apply(template);

        List<UUID> source = identifiers(template);
        List<UUID> copy = identifiers(applied);
        assertThat(source).hasSameSizeAs(copy);
        assertThat(copy).doesNotContainAnyElementsOf(source);
    }

    @Test
    void aCopyStartsAsADraftOwnedByTheClientAndAuthoredByTheTrainer() {
        TrainingPlan template = templateWithContent();

        TrainingPlan applied = apply(template);

        assertThat(applied.getStatus()).isEqualTo(PlanStatus.DRAFT);
        assertThat(applied.getKind()).isEqualTo(PlanKind.PERSONAL);
        assertThat(applied.getOwnerUserId()).isEqualTo(CLIENT);
        assertThat(applied.getAuthorUserId()).isEqualTo(TRAINER);
    }

    @Test
    void aCopyPreservesTheStructureItWasMadeFrom() {
        TrainingPlan template = templateWithContent();

        TrainingPlan applied = apply(template);

        PlanDay day = applied.days().getFirst();
        assertThat(day.blocks()).hasSize(1);
        PlanBlock block = day.blocks().getFirst();
        assertThat(block.getType()).isEqualTo(com.fitness.plan.api.BlockType.SUPERSET);
        assertThat(block.exercises())
                .extracting(PlanBlockExercise::getExerciseId)
                .containsExactly(BENCH_PRESS, FLYES);
        PlanBlockExercise detailed = block.exercises().getFirst();
        assertThat(detailed.isDetailedMode()).isTrue();
        assertThat(detailed.sets()).hasSize(3);
        assertThat(detailed.sets().getLast().steps()).hasSize(3);
    }

    private static TrainingPlan templateWithContent() {
        TrainingPlan template = template();
        PlanDay day = day(template, "Push");
        PlanBlock block = single(day, BENCH_PRESS);
        block.addExercise(UUID.randomUUID(), FLYES, targets(new BigDecimal("16.00")));
        block.replaceSets(block.exercises().getFirst(), List.of(
                new PlannedSet(SetPurpose.WARMUP, SetTechnique.NORMAL, false, false, false,
                        List.of(new PlannedStep(new BigDecimal("40.00"), 12, null, null))),
                PlannedSet.working(SetTechnique.NORMAL, false,
                        List.of(new PlannedStep(new BigDecimal("80.00"), 10, null, null))),
                new PlannedSet(SetPurpose.WORKING, SetTechnique.DROPSET, true, false, false, List.of(
                        new PlannedStep(new BigDecimal("100.00"), 8, null, null),
                        new PlannedStep(new BigDecimal("80.00"), 6, null, null),
                        new PlannedStep(new BigDecimal("60.00"), 5, null, null)))),
                IDENTIFIERS);
        return template;
    }

    private static TrainingPlan apply(TrainingPlan template) {
        return template.copyFor(
                UUID.randomUUID(), CLIENT, TRAINER, PlanKind.PERSONAL,
                template.details(), IDENTIFIERS, NOW);
    }

    private static PlanBlockExercise firstExercise(TrainingPlan plan) {
        return plan.days().getFirst().blocks().getFirst().exercises().getFirst();
    }

    private static List<UUID> identifiers(TrainingPlan plan) {
        List<UUID> ids = new ArrayList<>();
        ids.add(plan.getId());
        for (PlanDay day : plan.days()) {
            ids.add(day.getId());
            for (PlanBlock block : day.blocks()) {
                ids.add(block.getId());
                for (PlanBlockExercise exercise : block.exercises()) {
                    ids.add(exercise.getId());
                    for (PlanSet set : exercise.sets()) {
                        ids.add(set.getId());
                        set.steps().forEach(step -> ids.add(step.getId()));
                    }
                }
            }
        }
        return List.copyOf(ids);
    }
}
