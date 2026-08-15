package com.fitness.plan.web;

import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import com.fitness.plan.internal.domain.ExerciseTargets;
import com.fitness.plan.internal.domain.PlanDetails;
import com.fitness.plan.internal.domain.PlannedSet;
import com.fitness.plan.internal.domain.PlannedStep;
import com.fitness.plan.internal.domain.RepRange;
import com.fitness.plan.internal.domain.Tempo;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.service.AddPlanExerciseCommand;
import com.fitness.plan.internal.service.BlockSettingsCommand;
import com.fitness.plan.internal.service.DayCommand;
import com.fitness.plan.internal.service.MergeBlocksCommand;
import com.fitness.plan.internal.service.PlanBlockView;
import com.fitness.plan.internal.service.PlanDayView;
import com.fitness.plan.internal.service.PlanExerciseView;
import com.fitness.plan.internal.service.PlanSummaryView;
import com.fitness.plan.internal.service.PlanTreeView;
import com.fitness.plan.internal.service.UpdatePlanExerciseCommand;
import com.fitness.plan.web.dto.PlanRequests;
import com.fitness.plan.web.dto.PlanResponses;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Manual mapping between the transport shapes and the module's own commands and views. */
final class PlanWebMapper {

    private PlanWebMapper() {
    }

    static PlanDetails toDetails(PlanRequests.PlanDetailsRequest request) {
        return translating(() -> new PlanDetails(
                request.name(), request.description(), request.goal(), request.level(),
                request.durationWeeks()));
    }

    static DayCommand toDayCommand(PlanRequests.DayRequest request) {
        return new DayCommand(request.name(), request.note());
    }

    static AddPlanExerciseCommand toAddCommand(PlanRequests.AddExerciseRequest request) {
        return new AddPlanExerciseCommand(
                request.exerciseId(),
                translating(() -> new ExerciseTargets(
                        RepRange.of(request.targetRepsMin(), request.targetRepsMax()),
                        request.targetWeightKg(),
                        request.targetPercentOfOneRepMax(),
                        request.targetDurationSec(),
                        request.targetDistanceM(),
                        Tempo.parse(request.tempo()),
                        request.restSec(),
                        flag(request.lastSetToFailure()),
                        technique(request.plannedTechnique()),
                        request.note())),
                request.rounds(),
                request.restAfterRoundSec(),
                request.alternativeExerciseIds() == null ? List.of() : request.alternativeExerciseIds());
    }

    static UpdatePlanExerciseCommand toUpdateCommand(PlanRequests.UpdateExerciseRequest request) {
        return new UpdatePlanExerciseCommand(
                request.exerciseId(),
                translating(() -> new ExerciseTargets(
                        RepRange.of(request.targetRepsMin(), request.targetRepsMax()),
                        request.targetWeightKg(),
                        request.targetPercentOfOneRepMax(),
                        request.targetDurationSec(),
                        request.targetDistanceM(),
                        Tempo.parse(request.tempo()),
                        request.restSec(),
                        flag(request.lastSetToFailure()),
                        technique(request.plannedTechnique()),
                        request.note())),
                request.alternativeExerciseIds() == null ? List.of() : request.alternativeExerciseIds());
    }

    static BlockSettingsCommand toBlockCommand(PlanRequests.UpdateBlockRequest request) {
        Integer restInside = request.restInsideRoundSec();
        if (Boolean.FALSE.equals(request.circuit()) && restInside == null) {
            restInside = 0;
        }
        return new BlockSettingsCommand(
                request.rounds(), request.restAfterRoundSec(), restInside, request.note());
    }

    static MergeBlocksCommand toMergeCommand(PlanRequests.MergeBlocksRequest request) {
        return new MergeBlocksCommand(
                request.blockIds(), request.rounds(), request.restAfterRoundSec());
    }

    static List<PlannedSet> toPlannedSets(PlanRequests.ReplaceSetsRequest request) {
        return translating(() -> {
            List<PlannedSet> sets = new ArrayList<>(request.sets().size());
            for (PlanRequests.PlannedSetRequest set : request.sets()) {
                List<PlannedStep> steps = new ArrayList<>(set.steps().size());
                for (PlanRequests.PlannedStepRequest step : set.steps()) {
                    steps.add(new PlannedStep(
                            step.weightKg(), step.reps(), step.durationSec(), step.distanceM()));
                }
                sets.add(new PlannedSet(
                        set.purpose(), set.technique(), flag(set.toFailure()),
                        flag(set.forcedReps()), flag(set.cheating()), steps));
            }
            return List.copyOf(sets);
        });
    }

    static PlanResponses.PlanResponse toPlan(PlanSummaryView view) {
        return new PlanResponses.PlanResponse(
                view.id(), view.ownerUserId(), view.authorUserId(), view.name(), view.description(),
                view.goal(), view.level(), view.durationWeeks(), view.kind(), view.status(),
                view.dayCount(), view.createdAt(), view.updatedAt(), view.version());
    }

    static PlanResponses.PlanTreeResponse toTree(PlanTreeView view) {
        List<PlanResponses.DayResponse> days = new ArrayList<>(view.days().size());
        view.days().forEach(day -> days.add(toDay(day)));
        return new PlanResponses.PlanTreeResponse(
                view.id(), view.ownerUserId(), view.authorUserId(), view.name(), view.description(),
                view.goal(), view.level(), view.durationWeeks(), view.kind(), view.status(),
                view.createdAt(), view.updatedAt(), view.version(), days);
    }

    static PlanResponses.DayResponse toDay(PlanDayView view) {
        List<PlanResponses.BlockResponse> blocks = new ArrayList<>(view.blocks().size());
        view.blocks().forEach(block -> blocks.add(toBlock(block)));
        return new PlanResponses.DayResponse(
                view.id(), view.planId(), view.name(), view.orderIndex(), view.note(), blocks);
    }

    static PlanResponses.BlockResponse toBlock(PlanBlockView view) {
        List<PlanResponses.ExerciseResponse> exercises = new ArrayList<>(view.exercises().size());
        view.exercises().forEach(exercise -> exercises.add(toExercise(exercise)));
        return new PlanResponses.BlockResponse(
                view.id(), view.type(), view.orderIndex(), view.rounds(), view.restAfterRoundSec(),
                view.restInsideRoundSec(), view.note(), exercises);
    }

    static PlanResponses.ExerciseResponse toExercise(PlanExerciseView view) {
        List<PlanResponses.SetResponse> sets = new ArrayList<>(view.sets().size());
        view.sets().forEach(set -> sets.add(toSet(set)));
        return new PlanResponses.ExerciseResponse(
                view.id(), view.exerciseId(), view.exerciseName(), view.measurementType(),
                view.orderIndex(), view.targetRepsMin(), view.targetRepsMax(), view.targetWeightKg(),
                view.targetPercentOfOneRepMax(), view.targetDurationSec(), view.targetDistanceM(),
                view.tempo(), view.restSec(), view.effectiveRestSec(), view.lastSetToFailure(),
                view.plannedTechnique(), view.note(), view.detailedMode(),
                view.alternativeExerciseIds(), sets);
    }

    private static PlanResponses.SetResponse toSet(PlanSetSnapshot snapshot) {
        List<PlanResponses.StepResponse> steps = new ArrayList<>(snapshot.steps().size());
        for (PlanStepSnapshot step : snapshot.steps()) {
            steps.add(new PlanResponses.StepResponse(
                    step.orderIndex(), step.weightKg(), step.repsMin(), step.repsMax(),
                    step.durationSec(), step.distanceM()));
        }
        return new PlanResponses.SetResponse(
                snapshot.orderIndex(), snapshot.purpose(), snapshot.technique(), snapshot.toFailure(),
                snapshot.forcedReps(), snapshot.cheating(), steps);
    }

    /** docs/05 §5.8: an exercise that says nothing about its technique is an ordinary one. */
    private static SetTechnique technique(@Nullable SetTechnique requested) {
        return requested == null ? SetTechnique.NORMAL : requested;
    }

    /** An omitted flag is an unset flag; the request objects carry boxed booleans for that reason. */
    private static boolean flag(@Nullable Boolean requested) {
        return Boolean.TRUE.equals(requested);
    }

    private static <T> T translating(Supplier<T> mapping) {
        try {
            return mapping.get();
        } catch (IllegalArgumentException exception) {
            String detail = exception.getMessage();
            throw new BadRequestException(
                    ErrorCode.VALIDATION_FAILED,
                    detail == null || detail.isBlank() ? "The request body is invalid" : detail);
        }
    }
}
