package com.fitness.workout.internal.service;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.exercise.spi.ExerciseUsageSource;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * This module's contribution to {@code exercise}'s usage question.
 *
 * <p>docs/14 §14.6: an exercise that appears in any recorded session can never be physically
 * deleted, because deleting it would make somebody's history unreadable.
 *
 * <p>Bean named explicitly. {@code plan} declares an adapter for the same port, and two beans
 * colliding on simple name once stopped this application from starting (docs/31 decision 60).
 */
@Component("workoutExerciseUsageAdapter")
@RequiredArgsConstructor
public class ExerciseUsageAdapter implements ExerciseUsagePort {

    private final WorkoutStore store;

    @Override
    public ExerciseUsageSource source() {
        return ExerciseUsageSource.RECORDED_SESSION;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUsed(UUID exerciseId) {
        return store.isExerciseRecordedAnywhere(exerciseId);
    }
}
