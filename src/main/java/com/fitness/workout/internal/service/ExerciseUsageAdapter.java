package com.fitness.workout.internal.service;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The real answer to {@code exercise}'s usage question, replacing the stand-in that always said no.
 *
 * <p>docs/14 §14.6: an exercise that appears in any recorded session can never be physically
 * deleted, because deleting it would make somebody's history unreadable.
 *
 * <p>The port asks a single yes-or-no question and takes a single implementation, so this answers
 * only for sessions. Use in a <em>programme</em> is caught at the storage level instead — {@code
 * plan_block_exercise} keys into the catalogue — which refuses the delete but reports it as a
 * generic conflict rather than "this exercise is in use". Turning the port into a composite that
 * both modules contribute to would fix that; it belongs to {@code exercise}, so it is reported
 * rather than done here.
 */
@Component
@RequiredArgsConstructor
public class ExerciseUsageAdapter implements ExerciseUsagePort {

    private final WorkoutStore store;

    @Override
    @Transactional(readOnly = true)
    public boolean isUsed(UUID exerciseId) {
        return store.isExerciseRecordedAnywhere(exerciseId);
    }
}
