package com.fitness.plan.internal.mapper;

import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.api.PlanBlockSnapshot;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanDaySummary;
import com.fitness.plan.api.PlanExerciseSnapshot;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.internal.domain.PlanBlock;
import com.fitness.plan.internal.domain.PlanBlockExercise;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.service.PlanBlockView;
import com.fitness.plan.internal.service.PlanDayView;
import com.fitness.plan.internal.service.PlanExerciseView;
import com.fitness.plan.internal.service.PlanSummaryView;
import com.fitness.plan.internal.service.PlanTreeView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Manual mapping from the aggregate to the read models. Both models draw their sets from
 * {@link PlanBlockExercise#effectiveSets(int)}, so the builder and a workout see the same sets and
 * only one of the two modes ever has to be understood.
 */
public final class PlanTreeMapper {

    private PlanTreeMapper() {
    }

    /** Every catalogue identifier the tree refers to, for one batched lookup through the facade. */
    public static Set<UUID> exerciseIds(TrainingPlan plan) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (PlanDay day : plan.days()) {
            collectExerciseIds(day, ids);
        }
        return Set.copyOf(ids);
    }

    public static Set<UUID> exerciseIds(PlanDay day) {
        Set<UUID> ids = new LinkedHashSet<>();
        collectExerciseIds(day, ids);
        return Set.copyOf(ids);
    }

    public static Set<UUID> exerciseIds(PlanBlock block) {
        Set<UUID> ids = new LinkedHashSet<>();
        collectExerciseIds(block, ids);
        return Set.copyOf(ids);
    }

    public static PlanSummaryView toSummary(TrainingPlan plan) {
        return new PlanSummaryView(
                plan.getId(),
                plan.getOwnerUserId(),
                plan.getAuthorUserId(),
                plan.getName(),
                plan.getDescription(),
                plan.getGoal(),
                plan.getLevel(),
                plan.getDurationWeeks(),
                plan.getKind(),
                plan.getStatus(),
                plan.days().size(),
                plan.getCreatedAt(),
                plan.getUpdatedAt(),
                plan.version());
    }

    public static PlanTreeView toTree(TrainingPlan plan, Map<UUID, ExerciseSummary> catalogue) {
        List<PlanDayView> days = new ArrayList<>(plan.days().size());
        for (PlanDay day : plan.days()) {
            days.add(toDay(day, catalogue));
        }
        return new PlanTreeView(
                plan.getId(),
                plan.getOwnerUserId(),
                plan.getAuthorUserId(),
                plan.getName(),
                plan.getDescription(),
                plan.getGoal(),
                plan.getLevel(),
                plan.getDurationWeeks(),
                plan.getKind(),
                plan.getStatus(),
                plan.getCreatedAt(),
                plan.getUpdatedAt(),
                plan.version(),
                days);
    }

    public static PlanDayView toDay(PlanDay day, Map<UUID, ExerciseSummary> catalogue) {
        List<PlanBlockView> blocks = new ArrayList<>(day.blocks().size());
        for (PlanBlock block : day.blocks()) {
            blocks.add(toBlock(block, catalogue));
        }
        return new PlanDayView(
                day.getId(), day.getPlan().getId(), day.getName(), day.getOrderIndex(), day.getNote(), blocks);
    }

    public static PlanDaySummary toDaySummary(PlanDay day) {
        return new PlanDaySummary(
                day.getId(),
                day.getPlan().getId(),
                day.getName(),
                day.getOrderIndex(),
                day.blocks().size(),
                day.exerciseCount());
    }

    /**
     * The contract {@code workout} freezes into a session. Plain records all the way down, and the
     * sets are already concrete: nothing downstream has to know that simple mode exists.
     */
    public static PlanDaySnapshot toSnapshot(PlanDay day, Map<UUID, ExerciseSummary> catalogue) {
        TrainingPlan plan = day.getPlan();
        List<PlanBlockSnapshot> blocks = new ArrayList<>(day.blocks().size());
        for (PlanBlock block : day.blocks()) {
            List<PlanExerciseSnapshot> exercises = new ArrayList<>(block.exercises().size());
            for (PlanBlockExercise exercise : block.exercises()) {
                exercises.add(toExerciseSnapshot(exercise, block, catalogue));
            }
            blocks.add(new PlanBlockSnapshot(
                    block.getId(),
                    block.getType(),
                    block.getOrderIndex(),
                    block.getRounds(),
                    block.getRestAfterRoundSec(),
                    block.getRestInsideRoundSec(),
                    block.getNote(),
                    exercises));
        }
        return new PlanDaySnapshot(
                plan.getId(),
                day.getId(),
                plan.getOwnerUserId(),
                plan.getName(),
                day.getName(),
                day.getOrderIndex(),
                day.getNote(),
                blocks);
    }

    public static PlanBlockView toBlock(PlanBlock block, Map<UUID, ExerciseSummary> catalogue) {
        List<PlanExerciseView> exercises = new ArrayList<>(block.exercises().size());
        for (PlanBlockExercise exercise : block.exercises()) {
            exercises.add(toExercise(exercise, block, catalogue));
        }
        return new PlanBlockView(
                block.getId(),
                block.getType(),
                block.getOrderIndex(),
                block.getRounds(),
                block.getRestAfterRoundSec(),
                block.getRestInsideRoundSec(),
                block.getNote(),
                exercises);
    }

    public static PlanExerciseView toExercise(
            PlanBlockExercise exercise, PlanBlock block, Map<UUID, ExerciseSummary> catalogue) {
        ExerciseSummary summary = require(catalogue, exercise.getExerciseId());
        return new PlanExerciseView(
                exercise.getId(),
                exercise.getExerciseId(),
                summary.name(),
                summary.measurementType(),
                exercise.getOrderIndex(),
                exercise.getTargetRepsMin(),
                exercise.getTargetRepsMax(),
                exercise.getTargetWeightKg(),
                exercise.getTargetPercentOfOneRepMax(),
                exercise.getTargetDurationSec(),
                exercise.getTargetDistanceM(),
                exercise.getTempo(),
                exercise.getRestSec(),
                exercise.effectiveRestSec(block.getRestAfterRoundSec()),
                exercise.isLastSetToFailure(),
                exercise.getPlannedTechnique(),
                exercise.getNote(),
                exercise.isDetailedMode(),
                exercise.alternativeExerciseIds(),
                exercise.effectiveSets(block.getRounds()));
    }

    private static PlanExerciseSnapshot toExerciseSnapshot(
            PlanBlockExercise exercise, PlanBlock block, Map<UUID, ExerciseSummary> catalogue) {
        ExerciseSummary summary = require(catalogue, exercise.getExerciseId());
        List<PlanSetSnapshot> sets = exercise.effectiveSets(block.getRounds());
        return new PlanExerciseSnapshot(
                exercise.getId(),
                exercise.getExerciseId(),
                summary.name(),
                summary.measurementType(),
                exercise.getOrderIndex(),
                exercise.getTargetRepsMin(),
                exercise.getTargetRepsMax(),
                exercise.getTargetWeightKg(),
                exercise.getTargetPercentOfOneRepMax(),
                exercise.getTargetDurationSec(),
                exercise.getTargetDistanceM(),
                exercise.getTempo(),
                exercise.effectiveRestSec(block.getRestAfterRoundSec()),
                exercise.isLastSetToFailure(),
                exercise.getNote(),
                exercise.alternativeExerciseIds(),
                sets);
    }

    private static void collectExerciseIds(PlanDay day, Set<UUID> ids) {
        for (PlanBlock block : day.blocks()) {
            collectExerciseIds(block, ids);
        }
    }

    /**
     * Only the planned movements, not their alternatives: an alternative travels as an identifier
     * and is resolved by the catalogue screen when somebody actually reaches for it, so pulling its
     * name here would widen every tree read for nothing.
     */
    private static void collectExerciseIds(PlanBlock block, Set<UUID> ids) {
        for (PlanBlockExercise exercise : block.exercises()) {
            ids.add(exercise.getExerciseId());
        }
    }

    private static ExerciseSummary require(Map<UUID, ExerciseSummary> catalogue, UUID exerciseId) {
        ExerciseSummary summary = catalogue.get(exerciseId);
        if (summary == null) {
            throw new IllegalStateException("The catalogue no longer knows exercise " + exerciseId);
        }
        return summary;
    }
}
