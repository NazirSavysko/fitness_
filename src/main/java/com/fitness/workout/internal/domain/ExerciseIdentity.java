package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import java.util.Objects;

/**
 * The name and the measurement type of a catalogue exercise, frozen at the moment a session first
 * mentions it.
 *
 * <p>docs/23 §23.4 duplicates both into {@code workout_exercise} on purpose: if the exercise is
 * renamed or hidden afterwards, the history has to stay readable exactly as it was recorded.
 */
public record ExerciseIdentity(String name, MeasurementType measurementType) {

    public ExerciseIdentity {
        name = WorkoutNumbers.requiredText(name, 120, "name");
        Objects.requireNonNull(measurementType, "measurementType");
    }

    /**
     * Resolves the identity to freeze for one exercise. An exercise the session already holds keeps
     * the identity it was recorded with; only one it has never seen is looked up afresh.
     */
    @FunctionalInterface
    public interface Resolver {

        ExerciseIdentity resolve(java.util.UUID exerciseId);
    }
}
