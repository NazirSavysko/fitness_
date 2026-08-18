package com.fitness.plan.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.plan.internal.domain.PlanBlock;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.plan.internal.repository.PlanStore;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Training day level operations, including the merge that turns single blocks into a superset. */
@Service
@RequiredArgsConstructor
public class PlanDayService {

    private final PlanStore store;
    private final PlanLookup lookup;
    private final PlanCatalogue catalogue;
    private final PlanExerciseSupport support;
    private final PlanAccessRules access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PlanDayView get(UUID planDayId) {
        CurrentUser user = access.requireVerifiedUser();
        PlanLookup.LocatedDay located = lookup.requireDay(planDayId);
        access.requireReadable(located.plan(), user);
        return dayView(located.day());
    }

    @Transactional
    public PlanDayView update(UUID planDayId, DayCommand command) {
        PlanDay day = editableDay(planDayId).day();
        PlanErrors.run(() -> day.rename(command.name(), command.note()));
        day.getPlan().touch(clock.instant());
        return dayView(day);
    }

    @Transactional
    public void delete(UUID planDayId) {
        PlanLookup.LocatedDay located = editableDay(planDayId);
        located.plan().removeDay(planDayId, clock.instant());
    }

    /**
     * docs/05 §5.4: a day may be duplicated inside its programme or copied into another programme
     * of the same person. Either way the copy is independent, down to the last step.
     */
    @Transactional
    public PlanDayView copy(UUID planDayId, @Nullable UUID targetPlanId) {
        CurrentUser user = access.requireVerifiedUser();
        PlanLookup.LocatedDay located = lookup.requireDay(planDayId);
        access.requireReadable(located.plan(), user);
        if (targetPlanId == null || targetPlanId.equals(located.plan().getId())) {
            access.requireEditable(located.plan(), user);
            PlanDay copy = PlanErrors.get(() -> located.plan()
                    .duplicateDay(planDayId, UUID::randomUUID, clock.instant())
                    .orElseThrow(PlanErrors::dayNotFound));
            return dayView(copy);
        }
        TrainingPlan target = lookup.requireTree(targetPlanId);
        access.requireEditable(target, user);
        PlanDay copy = PlanErrors.get(() ->
                target.adoptDay(located.day(), UUID::randomUUID, clock.instant()));
        store.save(target);
        return dayView(copy);
    }

    /** docs/05 §5.5: adding an exercise creates a block of type {@code SINGLE} around it. */
    @Transactional
    public PlanBlockView addExercise(UUID planDayId, AddPlanExerciseCommand command) {
        PlanLookup.LocatedDay located = editableDay(planDayId);
        PlanExerciseSupport.ResolvedExercise resolved = support.resolve(
                command.exerciseId(), command.targets(), command.alternativeExerciseIds(),
                located.plan().getOwnerUserId());
        PlanBlock block = PlanErrors.get(() -> {
            PlanBlock created = located.day().addSingleBlock(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    command.exerciseId(),
                    resolved.targets(),
                    PlanExerciseSupport.roundsOrDefault(command.rounds()),
                    PlanExerciseSupport.restOrDefault(command.restAfterRoundSec(), resolved.summary().character()));
            created.exercises().getFirst().replaceAlternatives(command.alternativeExerciseIds());
            return created;
        });
        located.plan().touch(clock.instant());
        return blockView(block);
    }

    @Transactional
    public PlanDayView reorderBlocks(UUID planDayId, List<UUID> orderedBlockIds) {
        PlanLookup.LocatedDay located = editableDay(planDayId);
        if (!PlanErrors.get(() -> located.day().reorderBlocks(orderedBlockIds))) {
            throw PlanErrors.orderMismatch();
        }
        located.plan().touch(clock.instant());
        return dayView(located.day());
    }

    /**
     * docs/05 §5.5: several single blocks become one, the type following from how many exercises
     * result. Blocks belonging to another day are rejected, because merge works within one day.
     */
    @Transactional
    public PlanBlockView merge(UUID planDayId, MergeBlocksCommand command) {
        PlanLookup.LocatedDay located = editableDay(planDayId);
        PlanBlock merged = PlanErrors.requireMerged(PlanErrors.get(() -> located.day().merge(
                command.blockIds(), command.rounds(), command.restAfterRoundSec(), UUID::randomUUID)));
        located.plan().touch(clock.instant());
        return blockView(merged);
    }

    private PlanLookup.LocatedDay editableDay(UUID planDayId) {
        CurrentUser user = access.requireVerifiedUser();
        PlanLookup.LocatedDay located = lookup.requireDay(planDayId);
        access.requireEditable(located.plan(), user);
        access.requireDayNotInProgress(planDayId);
        return located;
    }

    private PlanDayView dayView(PlanDay day) {
        return PlanTreeMapper.toDay(day, catalogue.summaries(PlanTreeMapper.exerciseIds(day)));
    }

    private PlanBlockView blockView(PlanBlock block) {
        return PlanTreeMapper.toBlock(block, catalogue.summaries(PlanTreeMapper.exerciseIds(block)));
    }
}
