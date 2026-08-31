package com.fitness.workout.web;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.api.LastPerformance;
import com.fitness.workout.internal.domain.RecordedBlock;
import com.fitness.workout.internal.domain.RecordedExercise;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.RecordedSet;
import com.fitness.workout.internal.domain.RecordedStep;
import com.fitness.workout.internal.service.StartSessionCommand;
import com.fitness.workout.internal.service.SubmitSessionCommand;
import com.fitness.workout.internal.service.WorkoutViews;
import com.fitness.workout.spi.MediaPort;
import com.fitness.workout.web.dto.WorkoutRequests;
import com.fitness.workout.web.dto.WorkoutResponses;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Manual mapping between the transport shapes and the module's own commands and views. */
final class WorkoutWebMapper {

    private WorkoutWebMapper() {
    }

    static StartSessionCommand toStartCommand(WorkoutRequests.StartWorkoutRequest request) {
        return new StartSessionCommand(
                request.workoutId(), request.planDayId(), request.dayName(),
                request.startedAt(), zone(request.timezone()));
    }

    static SubmitSessionCommand toSubmitCommand(
            UUID workoutId, WorkoutRequests.SubmitWorkoutRequest request) {
        return new SubmitSessionCommand(
                workoutId,
                request.planDayId(),
                request.startedAt(),
                zone(request.timezone()),
                translating(() -> toRecordedSession(request)));
    }

    static MediaPort.VideoUploadRequest toVideoRequest(WorkoutRequests.VideoUploadRequest request) {
        return new MediaPort.VideoUploadRequest(
                request.contentType(), request.sizeBytes(), request.durationSec());
    }

    static WorkoutResponses.PersonalRecordResponse toPersonalRecord(
            com.fitness.workout.api.PersonalRecordSummary record) {
        return new WorkoutResponses.PersonalRecordResponse(
                record.exerciseId(), record.exerciseName(), record.recordType(), record.value(),
                record.workoutSetId(), record.achievedAt(), record.justSet());
    }

    static WorkoutResponses.VideoTicketResponse toTicket(MediaPort.MediaUploadTicket ticket) {
        return new WorkoutResponses.VideoTicketResponse(
                ticket.mediaFileId(), ticket.uploadUrl(), ticket.expiresAt());
    }

    static WorkoutResponses.LastPerformanceResponse toLastPerformance(LastPerformance performance) {
        List<WorkoutResponses.PerformedSetResponse> sets = new ArrayList<>(performance.sets().size());
        for (LastPerformance.PerformedSet set : performance.sets()) {
            sets.add(new WorkoutResponses.PerformedSetResponse(
                    set.setNumber(), set.weightKg(), set.reps(), set.durationSec(), set.distanceM()));
        }
        return new WorkoutResponses.LastPerformanceResponse(
                performance.exerciseId(), performance.workoutId(), performance.performedAt(), sets);
    }

    static WorkoutResponses.SessionResponse toSession(WorkoutViews.Session view) {
        List<WorkoutResponses.BlockResponse> blocks = new ArrayList<>(view.blocks().size());
        view.blocks().forEach(block -> blocks.add(toBlock(block)));
        return new WorkoutResponses.SessionResponse(
                view.id(), view.userId(), view.planId(), view.planDayId(), view.dayName(), view.status(),
                view.startedAt(), view.finishedAt(), view.workoutDate(), view.userTimezone(), view.note(),
                view.totalTonnageKg(), view.totalReps(), view.totalSets(), view.durationSec(),
                view.fatigueIndex(), view.version(), blocks);
    }

    private static WorkoutResponses.BlockResponse toBlock(WorkoutViews.Block view) {
        List<WorkoutResponses.ExerciseResponse> exercises = new ArrayList<>(view.exercises().size());
        view.exercises().forEach(exercise -> exercises.add(toExercise(exercise)));
        return new WorkoutResponses.BlockResponse(
                view.id(), view.type(), view.orderIndex(), view.plannedRounds(),
                view.completedRounds(), view.restAfterRoundSec(), exercises);
    }

    private static WorkoutResponses.ExerciseResponse toExercise(WorkoutViews.Exercise view) {
        List<WorkoutResponses.SetResponse> sets = new ArrayList<>(view.sets().size());
        view.sets().forEach(set -> sets.add(toSet(set)));
        return new WorkoutResponses.ExerciseResponse(
                view.id(), view.exerciseId(), view.exerciseName(), view.measurementType(),
                view.orderIndex(), view.note(), view.skipped(), view.tonnageKg(), view.reps(),
                view.workingSets(), view.fatigueLastPct(), view.fatigueAvgPct(), sets);
    }

    private static WorkoutResponses.SetResponse toSet(WorkoutViews.Set view) {
        List<WorkoutResponses.StepResponse> steps = new ArrayList<>(view.steps().size());
        view.steps().forEach(step -> steps.add(new WorkoutResponses.StepResponse(
                step.stepNumber(), step.weightKg(), step.reps(), step.durationSec(), step.distanceM())));
        List<WorkoutResponses.VideoResponse> videos = new ArrayList<>(view.videos().size());
        view.videos().forEach(video -> videos.add(new WorkoutResponses.VideoResponse(
                video.id(), video.mediaFileId(), video.uploadedAt())));
        return new WorkoutResponses.SetResponse(
                view.id(), view.setNumber(), view.roundNumber(), view.purpose(), view.technique(),
                view.toFailure(), view.forcedReps(), view.cheating(), view.rpe(), view.completedAt(),
                view.restTakenSec(), view.plannedWeightKg(), view.plannedReps(), view.tonnageKg(),
                view.totalReps(), view.fatiguePct(), view.performed(), steps, videos);
    }

    private static RecordedSession toRecordedSession(WorkoutRequests.SubmitWorkoutRequest request) {
        List<RecordedBlock> blocks = new ArrayList<>(request.blocks().size());
        for (WorkoutRequests.BlockRequest block : request.blocks()) {
            List<RecordedExercise> exercises = new ArrayList<>(block.exercises().size());
            for (WorkoutRequests.ExerciseRequest exercise : block.exercises()) {
                exercises.add(new RecordedExercise(
                        exercise.exerciseId(), exercise.note(), flag(exercise.skipped()),
                        toRecordedSets(exercise.sets())));
            }
            blocks.add(new RecordedBlock(
                    block.type(), block.plannedRounds(),
                    block.restAfterRoundSec() == null ? 0 : block.restAfterRoundSec(), exercises));
        }
        return new RecordedSession(request.dayName(), request.note(), blocks);
    }

    private static List<RecordedSet> toRecordedSets(
            @Nullable List<WorkoutRequests.SetRequest> requested) {
        if (requested == null) {
            return List.of();
        }
        List<RecordedSet> sets = new ArrayList<>(requested.size());
        for (WorkoutRequests.SetRequest set : requested) {
            List<RecordedStep> steps = new ArrayList<>();
            if (set.steps() != null) {
                for (WorkoutRequests.StepRequest step : set.steps()) {
                    steps.add(new RecordedStep(
                            step.weightKg(), step.reps(), step.durationSec(), step.distanceM()));
                }
            }
            sets.add(new RecordedSet(
                    set.roundNumber() == null ? 1 : set.roundNumber(),
                    set.purpose(), set.technique(), flag(set.toFailure()), flag(set.forcedReps()),
                    flag(set.cheating()), set.rpe(), set.completedAt(), set.restTakenSec(),
                    set.plannedWeightKg(), set.plannedReps(), steps));
        }
        return List.copyOf(sets);
    }

    private static boolean flag(@Nullable Boolean requested) {
        return Boolean.TRUE.equals(requested);
    }

    private static ZoneId zone(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (java.time.DateTimeException exception) {
            throw new BadRequestException(
                    ErrorCode.VALIDATION_FAILED, "Unknown time zone " + timezone);
        }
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
