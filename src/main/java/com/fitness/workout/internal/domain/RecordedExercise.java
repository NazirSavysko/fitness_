package com.fitness.workout.internal.domain;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One exercise of a recorded session. Only the catalogue identifier travels: the name and the
 * measurement type are resolved by the server and then frozen, so that a later rename in the
 * catalogue cannot rewrite what a person did (docs/31 item 17).
 *
 * <p>A skipped exercise carries no sets. Substituting one mid-session leaves the original entry
 * with the sets already recorded against it and adds a second entry — history is not rewritten
 * inside a session either.
 */
public record RecordedExercise(
        UUID exerciseId,
        @Nullable String note,
        boolean skipped,
        List<RecordedSet> sets
) {

    public RecordedExercise {
        Objects.requireNonNull(exerciseId, "exerciseId");
        note = WorkoutNumbers.optionalText(note, WorkoutLimits.MAX_EXERCISE_NOTE_LENGTH, "note");
        sets = List.copyOf(sets);
        if (sets.size() > WorkoutLimits.MAX_SETS_PER_EXERCISE) {
            throw new IllegalArgumentException(
                    "An exercise may hold at most " + WorkoutLimits.MAX_SETS_PER_EXERCISE + " sets");
        }
        if (skipped && !sets.isEmpty()) {
            throw new IllegalArgumentException("A skipped exercise cannot carry recorded sets");
        }
    }
}
