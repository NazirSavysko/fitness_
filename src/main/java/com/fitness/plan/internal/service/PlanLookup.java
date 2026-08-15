package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.PlanBlock;
import com.fitness.plan.internal.domain.PlanBlockExercise;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.repository.PlanStore;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Resolves a node addressed by its own identifier back to the aggregate that owns it.
 *
 * <p>The URLs stay two levels deep by addressing blocks and block exercises directly, but every
 * mutation still runs against the whole programme, which is the only object that can keep ordering
 * contiguous across a merge, a split or a delete.
 */
@Component
@RequiredArgsConstructor
class PlanLookup {

    private final PlanStore store;

    TrainingPlan requireTree(UUID planId) {
        return store.loadTree(planId).orElseThrow(PlanErrors::planNotFound);
    }

    LocatedDay requireDay(UUID planDayId) {
        UUID planId = store.findPlanIdOfDay(planDayId).orElseThrow(PlanErrors::dayNotFound);
        TrainingPlan plan = requireTree(planId);
        PlanDay day = plan.day(planDayId).orElseThrow(PlanErrors::dayNotFound);
        return new LocatedDay(plan, day);
    }

    LocatedBlock requireBlock(UUID planBlockId) {
        UUID dayId = store.findDayIdOfBlock(planBlockId).orElseThrow(PlanErrors::blockNotFound);
        LocatedDay located = requireDay(dayId);
        PlanBlock block = located.day().block(planBlockId).orElseThrow(PlanErrors::blockNotFound);
        return new LocatedBlock(located.plan(), located.day(), block);
    }

    LocatedExercise requireExercise(UUID planExerciseId) {
        UUID dayId = store.findDayIdOfExercise(planExerciseId).orElseThrow(PlanErrors::exerciseNotFound);
        LocatedDay located = requireDay(dayId);
        PlanBlockExercise exercise = located.day().exercise(planExerciseId)
                .orElseThrow(PlanErrors::exerciseNotFound);
        return new LocatedExercise(located.plan(), located.day(), exercise.getBlock(), exercise);
    }

    record LocatedDay(TrainingPlan plan, PlanDay day) {
    }

    record LocatedBlock(TrainingPlan plan, PlanDay day, PlanBlock block) {
    }

    record LocatedExercise(TrainingPlan plan, PlanDay day, PlanBlock block, PlanBlockExercise exercise) {
    }
}
