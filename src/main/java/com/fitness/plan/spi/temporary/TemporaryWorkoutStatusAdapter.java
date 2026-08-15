package com.fitness.plan.spi.temporary;

import com.fitness.plan.spi.WorkoutStatusPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Until {@code workout} exists no workout has ever been recorded, so no day is in progress and
 * every plan is still deletable.
 */
@Component
@TemporaryPortImplementation(replacedBy = "workout")
public class TemporaryWorkoutStatusAdapter implements WorkoutStatusPort {

    @Override
    public boolean isDayInProgress(UUID planDayId) {
        return false;
    }

    @Override
    public boolean hasAnyWorkout(UUID planId) {
        return false;
    }
}
