package com.fitness.workout.internal.domain;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The complete state of a session as the client holds it.
 *
 * <p>The client is the source of truth while a session is running — it is the only copy that exists
 * in a basement gym with no signal — so it submits everything, not a delta (docs/07 §7.8).
 */
public record RecordedSession(
        @Nullable String dayName,
        @Nullable String note,
        List<RecordedBlock> blocks
) {

    public RecordedSession {
        dayName = WorkoutNumbers.optionalText(dayName, WorkoutLimits.MAX_NAME_LENGTH, "dayName");
        note = WorkoutNumbers.optionalText(note, WorkoutLimits.MAX_NOTE_LENGTH, "note");
        blocks = List.copyOf(blocks);
    }

    /** Every catalogue exercise the submission mentions, for one batched lookup. */
    public java.util.Set<UUID> exerciseIds() {
        java.util.LinkedHashSet<UUID> ids = new java.util.LinkedHashSet<>();
        for (RecordedBlock block : blocks) {
            for (RecordedExercise exercise : block.exercises()) {
                ids.add(exercise.exerciseId());
            }
        }
        return java.util.Set.copyOf(ids);
    }
}
