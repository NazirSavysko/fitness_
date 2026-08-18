package com.fitness.exercise.spi;

import java.util.UUID;

/**
 * One module's answer to "is anything of yours using this exercise?".
 *
 * <p>Deliberately many implementations, one per module that can hold a reference into the
 * catalogue. {@code exercise} sits below both {@code plan} and {@code workout} and cannot ask
 * either of them anything directly, so each contributes an answer here and {@code exercise}
 * combines them.
 *
 * <p>Every implementation must name itself through {@link #source()}. A composite that could only
 * count its contributors would be back to reporting a generic conflict, which is the defect this
 * interface exists to fix.
 */
public interface ExerciseUsagePort {

    /** Which kind of use this implementation reports. Distinct across implementations. */
    ExerciseUsageSource source();

    boolean isUsed(UUID exerciseId);
}
