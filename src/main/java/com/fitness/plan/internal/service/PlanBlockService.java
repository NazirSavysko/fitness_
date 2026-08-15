package com.fitness.plan.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.plan.internal.domain.PlanBlock;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Block level operations, including the split that turns a superset back into single blocks. */
@Service
@RequiredArgsConstructor
public class PlanBlockService {

    private final PlanLookup lookup;
    private final PlanCatalogue catalogue;
    private final PlanExerciseSupport support;
    private final PlanAccessRules access;
    private final Clock clock;

    @Transactional
    public PlanBlockView update(UUID planBlockId, BlockSettingsCommand command) {
        PlanLookup.LocatedBlock located = editableBlock(planBlockId);
        PlanErrors.run(() -> located.block().configure(
                command.rounds(),
                command.restAfterRoundSec(),
                command.restInsideRoundSec(),
                command.note(),
                UUID::randomUUID));
        located.plan().touch(clock.instant());
        return blockView(located.block());
    }

    /** The reverse of a merge: the exercises come back out as single blocks, in place and in order. */
    @Transactional
    public List<PlanBlockView> split(UUID planBlockId) {
        PlanLookup.LocatedBlock located = editableBlock(planBlockId);
        List<PlanBlock> blocks = PlanErrors.requireSplit(PlanErrors.get(() ->
                located.day().split(located.block(), UUID::randomUUID)));
        located.plan().touch(clock.instant());
        List<PlanBlockView> views = new ArrayList<>(blocks.size());
        blocks.forEach(block -> views.add(blockView(block)));
        return List.copyOf(views);
    }

    @Transactional
    public void delete(UUID planBlockId) {
        PlanLookup.LocatedBlock located = editableBlock(planBlockId);
        located.day().removeBlock(planBlockId);
        located.plan().touch(clock.instant());
    }

    /**
     * docs/06 §6.3: a second exercise turns a single block into a superset. The transition is the
     * domain's, not this method's.
     */
    @Transactional
    public PlanBlockView addExercise(UUID planBlockId, AddPlanExerciseCommand command) {
        PlanLookup.LocatedBlock located = editableBlock(planBlockId);
        PlanExerciseSupport.ResolvedExercise resolved = support.resolve(
                command.exerciseId(), command.targets(), command.alternativeExerciseIds(),
                located.plan().getOwnerUserId());
        PlanErrors.run(() -> located.block()
                .addExercise(UUID.randomUUID(), command.exerciseId(), resolved.targets())
                .replaceAlternatives(command.alternativeExerciseIds()));
        located.plan().touch(clock.instant());
        return blockView(located.block());
    }

    @Transactional
    public PlanBlockView reorderExercises(UUID planBlockId, List<UUID> orderedExerciseIds) {
        PlanLookup.LocatedBlock located = editableBlock(planBlockId);
        if (!PlanErrors.get(() -> located.block().reorderExercises(orderedExerciseIds))) {
            throw PlanErrors.orderMismatch();
        }
        located.plan().touch(clock.instant());
        return blockView(located.block());
    }

    private PlanLookup.LocatedBlock editableBlock(UUID planBlockId) {
        CurrentUser user = access.requireVerifiedUser();
        PlanLookup.LocatedBlock located = lookup.requireBlock(planBlockId);
        access.requireEditable(located.plan(), user);
        access.requireDayNotInProgress(located.day().getId());
        return located;
    }

    private PlanBlockView blockView(PlanBlock block) {
        return PlanTreeMapper.toBlock(block, catalogue.summaries(PlanTreeMapper.exerciseIds(block)));
    }
}
