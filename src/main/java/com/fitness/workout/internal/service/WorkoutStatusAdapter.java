package com.fitness.workout.internal.service;

import com.fitness.plan.spi.WorkoutStatusPort;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The real answer to the questions {@code plan} has been asking a stand-in until now.
 *
 * <p>The dependency runs the right way round: {@code plan} declared the port and knows nothing
 * about this class, while {@code workout} sits above it and satisfies it.
 */
@Component
@RequiredArgsConstructor
public class WorkoutStatusAdapter implements WorkoutStatusPort {

    private final WorkoutStore store;

    /** docs/05 §5.9: a day being executed cannot move under the person doing it. */
    @Override
    @Transactional(readOnly = true)
    public boolean isDayInProgress(UUID planDayId) {
        return store.isPlanDayInProgress(planDayId);
    }

    /** docs/14 §14.3: a programme with a recorded session may be archived but never deleted. */
    @Override
    @Transactional(readOnly = true)
    public boolean hasAnyWorkout(UUID planId) {
        return store.hasAnyWorkoutForPlan(planId);
    }
}
