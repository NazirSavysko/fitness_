package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanStatus;
import com.fitness.plan.internal.domain.TrainingPlan;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/**
 * The only way into the tables of this module.
 *
 * <p>{@link #loadTree(UUID)} is the piece that matters: it materialises a whole programme in a
 * fixed number of queries — one per level — instead of walking lazy references and firing one
 * query per block. The count does not grow with the size of the programme.
 */
@Repository
@RequiredArgsConstructor
public class PlanStore {

    private static final Sort RECENT_FIRST =
            Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final TrainingPlanRepository plans;
    private final PlanDayRepository days;
    private final PlanBlockRepository blocks;
    private final PlanBlockExerciseRepository exercises;
    private final PlanSetRepository sets;

    public Optional<TrainingPlan> findById(UUID planId) {
        return plans.findById(planId);
    }

    /** Every programme this person owns, removed on account deletion (docs/21 §21.1). */
    public int deleteAllOwnedBy(UUID ownerUserId) {
        return plans.deleteAllOwnedBy(ownerUserId);
    }

    /**
     * Whether any programme, of anybody, plans this exercise — as the movement itself or as an
     * alternative offered in place of one. Answers {@code exercise}'s usage question (docs/04 §4.7);
     * both references are backed by their own index on {@code exercise_id}.
     */
    public boolean isExercisePlannedAnywhere(UUID exerciseId) {
        return exercises.existsByExerciseId(exerciseId)
                || exercises.existsByAlternativeExerciseId(exerciseId);
    }

    /** A fully materialised programme: five levels, six queries, no lazy reference left behind. */
    public Optional<TrainingPlan> loadTree(UUID planId) {
        Optional<TrainingPlan> root = plans.findTreeRoot(planId);
        if (root.isEmpty()) {
            return root;
        }
        days.findDaysWithBlocks(planId);
        blocks.findBlocksWithExercises(planId);
        exercises.findExercisesWithSets(planId);
        exercises.findExercisesWithAlternatives(planId);
        sets.findSetsWithSteps(planId);
        return root;
    }

    public Optional<TrainingPlan> findActive(UUID ownerUserId) {
        return plans.findByOwnerUserIdAndStatus(ownerUserId, PlanStatus.ACTIVE);
    }

    public Optional<UUID> findActivePlanId(UUID ownerUserId) {
        return plans.findIdsByOwnerAndStatus(ownerUserId, PlanStatus.ACTIVE).stream().findFirst();
    }

    public Page<TrainingPlan> listOwned(UUID ownerUserId, PlanKind kind, Pageable pageable) {
        return plans.findByOwnerUserIdAndKind(ownerUserId, kind, page(pageable));
    }

    public Page<TrainingPlan> listTemplates(UUID authorUserId, Pageable pageable) {
        return plans.findByAuthorUserIdAndKind(authorUserId, PlanKind.TEMPLATE, page(pageable));
    }

    public Optional<UUID> findPlanIdOfDay(UUID planDayId) {
        return days.findPlanId(planDayId);
    }

    public Optional<UUID> findPlanIdOfBlock(UUID planBlockId) {
        return blocks.findPlanId(planBlockId);
    }

    public Optional<UUID> findDayIdOfBlock(UUID planBlockId) {
        return blocks.findDayId(planBlockId);
    }

    public Optional<UUID> findPlanIdOfExercise(UUID planExerciseId) {
        return exercises.findPlanId(planExerciseId);
    }

    public Optional<UUID> findDayIdOfExercise(UUID planExerciseId) {
        return exercises.findDayId(planExerciseId);
    }

    public TrainingPlan save(TrainingPlan plan) {
        return plans.save(plan);
    }

    public void delete(TrainingPlan plan) {
        plans.delete(plan);
    }

    /**
     * Only one programme per person may be active, and the constraint enforcing it is a partial
     * unique index that cannot be deferred. Activation therefore writes the deactivation first.
     */
    public void flush() {
        plans.flush();
    }

    private static Pageable page(Pageable pageable) {
        int size = Math.max(1, Math.min(pageable.getPageSize(), 100));
        return PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, RECENT_FIRST);
    }
}
