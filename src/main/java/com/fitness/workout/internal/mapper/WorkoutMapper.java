package com.fitness.workout.internal.mapper;

import com.fitness.workout.api.WorkoutSummary;
import com.fitness.workout.internal.domain.WorkoutBlock;
import com.fitness.workout.internal.domain.WorkoutExercise;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.domain.WorkoutSet;
import com.fitness.workout.internal.domain.WorkoutSetStep;
import com.fitness.workout.internal.domain.WorkoutVideo;
import com.fitness.workout.internal.service.WorkoutViews;
import java.util.ArrayList;
import java.util.List;

/** Manual mapping from the aggregate to the read models. No entity leaves this class. */
public final class WorkoutMapper {

    private WorkoutMapper() {
    }

    public static WorkoutSummary toSummary(WorkoutSession session) {
        return new WorkoutSummary(
                session.getId(),
                session.getUserId(),
                session.getPlanId(),
                session.getPlanDayId(),
                session.getDayName(),
                session.getStatus(),
                session.getStartedAt(),
                session.getFinishedAt(),
                session.getWorkoutDate(),
                session.getTotalTonnageKg(),
                session.getTotalReps(),
                session.getTotalSets(),
                session.getDurationSec());
    }

    public static WorkoutViews.Session toSession(WorkoutSession session) {
        List<WorkoutViews.Block> blocks = new ArrayList<>(session.blocks().size());
        session.blocks().forEach(block -> blocks.add(toBlock(block)));
        return new WorkoutViews.Session(
                session.getId(),
                session.getUserId(),
                session.getPlanId(),
                session.getPlanDayId(),
                session.getDayName(),
                session.getStatus(),
                session.getStartedAt(),
                session.getFinishedAt(),
                session.getWorkoutDate(),
                session.getUserTimezone(),
                session.getNote(),
                session.getTotalTonnageKg(),
                session.getTotalReps(),
                session.getTotalSets(),
                session.getDurationSec(),
                session.getFatigueIndex(),
                session.version(),
                blocks);
    }

    private static WorkoutViews.Block toBlock(WorkoutBlock block) {
        List<WorkoutViews.Exercise> exercises = new ArrayList<>(block.exercises().size());
        block.exercises().forEach(exercise -> exercises.add(toExercise(exercise)));
        return new WorkoutViews.Block(
                block.getId(),
                block.getType(),
                block.getOrderIndex(),
                block.getPlannedRounds(),
                block.getCompletedRounds(),
                block.getRestAfterRoundSec(),
                exercises);
    }

    private static WorkoutViews.Exercise toExercise(WorkoutExercise exercise) {
        List<WorkoutViews.Set> sets = new ArrayList<>(exercise.sets().size());
        exercise.sets().forEach(set -> sets.add(toSet(set)));
        return new WorkoutViews.Exercise(
                exercise.getId(),
                exercise.getExerciseId(),
                exercise.getExerciseName(),
                exercise.getMeasurementType(),
                exercise.getOrderIndex(),
                exercise.getNote(),
                exercise.isSkipped(),
                exercise.getTonnageKg(),
                exercise.getReps(),
                exercise.getWorkingSets(),
                exercise.getFatigueLastPct(),
                exercise.getFatigueAvgPct(),
                sets);
    }

    private static WorkoutViews.Set toSet(WorkoutSet set) {
        List<WorkoutViews.Step> steps = new ArrayList<>(set.steps().size());
        for (WorkoutSetStep step : set.steps()) {
            steps.add(new WorkoutViews.Step(
                    step.getStepNumber(), step.getWeightKg(), step.getReps(),
                    step.getDurationSec(), step.getDistanceM()));
        }
        List<WorkoutViews.Video> videos = new ArrayList<>(set.videos().size());
        for (WorkoutVideo video : set.videos()) {
            videos.add(new WorkoutViews.Video(
                    video.getId(), video.getMediaFileId(), video.getUploadedAt()));
        }
        return new WorkoutViews.Set(
                set.getId(),
                set.getSetNumber(),
                set.getRoundNumber(),
                set.getPurpose(),
                set.getTechnique(),
                set.isToFailure(),
                set.isForcedReps(),
                set.isCheating(),
                set.getRpe(),
                set.getCompletedAt(),
                set.getRestTakenSec(),
                set.getPlannedWeightKg(),
                set.getPlannedReps(),
                set.getTonnageKg(),
                set.getTotalReps(),
                set.getFatiguePct(),
                set.performed(),
                steps,
                videos);
    }
}
