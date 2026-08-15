package com.fitness.workout.internal.domain;

import com.fitness.plan.api.BlockType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One block of a recorded session. The block level survives into the record because a superset is
 * counted by rounds while its exercises are counted by sets, and the two are never added together
 * (docs/06 §6.6, docs/31 item 29).
 */
public record RecordedBlock(
        BlockType type,
        int plannedRounds,
        int restAfterRoundSec,
        List<RecordedExercise> exercises
) {

    public RecordedBlock {
        Objects.requireNonNull(type, "type");
        plannedRounds = WorkoutNumbers.required(
                plannedRounds, WorkoutLimits.MIN_ROUNDS, WorkoutLimits.MAX_ROUNDS, "plannedRounds");
        restAfterRoundSec = WorkoutNumbers.required(restAfterRoundSec, 0, 600, "restAfterRoundSec");
        exercises = List.copyOf(exercises);
        if (exercises.isEmpty()) {
            throw new IllegalArgumentException("A block holds at least one exercise");
        }
        LinkedHashSet<UUID> seen = new LinkedHashSet<>();
        for (RecordedExercise exercise : exercises) {
            if (!seen.add(exercise.exerciseId())) {
                throw new IllegalArgumentException(
                        "The same exercise cannot appear twice inside one block");
            }
        }
    }

    /**
     * docs/08 §8.3: the sets of a block are its rounds. Warm-up rounds are left out for the same
     * reason warm-up sets are left out of every other metric.
     */
    public int completedRounds() {
        LinkedHashSet<Integer> rounds = new LinkedHashSet<>();
        for (RecordedExercise exercise : exercises) {
            for (RecordedSet set : exercise.sets()) {
                if (set.working() && set.performed()) {
                    rounds.add(set.roundNumber());
                }
            }
        }
        return rounds.size();
    }
}
