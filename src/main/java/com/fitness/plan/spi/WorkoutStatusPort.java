package com.fitness.plan.spi;

import java.util.UUID;

/**
 * What {@code plan} needs to know about recorded facts. The dependency direction is preserved:
 * {@code plan} never references {@code workout}, it declares this port and {@code workout}
 * satisfies it later.
 */
public interface WorkoutStatusPort {

    /**
     * Is a workout for this day currently in progress? A day being executed cannot be edited
     * (docs/05 §5.9).
     */
    boolean isDayInProgress(UUID planDayId);

    /**
     * Has any workout ever been performed against this plan? If so it may be archived but not
     * deleted (docs/14 §14.3).
     */
    boolean hasAnyWorkout(UUID planId);
}
