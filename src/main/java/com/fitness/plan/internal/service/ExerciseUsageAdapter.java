package com.fitness.plan.internal.service;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.exercise.spi.ExerciseUsageSource;
import com.fitness.plan.internal.repository.PlanStore;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * This module's contribution to {@code exercise}'s usage question (docs/04 §4.7).
 *
 * <p>Before this existed, an exercise planned in a programme was invisible to {@code exercise}: the
 * catalogue sits below {@code plan} and cannot ask it anything. The delete was still refused, by the
 * foreign key from {@code plan_block_exercise}, but only as a generic conflict — the person was told
 * their exercise was "in use" without being told by what.
 *
 * <p>Both references count. An exercise can be the planned movement, or an alternative offered in
 * place of one, and either keeps it alive.
 *
 * <p>Bean named explicitly, for the reason recorded on {@code workoutExerciseUsageAdapter}.
 */
@Component("planExerciseUsageAdapter")
@RequiredArgsConstructor
public class ExerciseUsageAdapter implements ExerciseUsagePort {

    private final PlanStore plans;

    @Override
    public ExerciseUsageSource source() {
        return ExerciseUsageSource.TRAINING_PROGRAMME;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUsed(UUID exerciseId) {
        return plans.isExercisePlannedAnywhere(exerciseId);
    }
}
