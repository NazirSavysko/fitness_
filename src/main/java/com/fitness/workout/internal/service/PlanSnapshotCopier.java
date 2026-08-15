package com.fitness.workout.internal.service;

import com.fitness.plan.api.PlanBlockSnapshot;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanExerciseSnapshot;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import com.fitness.workout.internal.domain.RecordedBlock;
import com.fitness.workout.internal.domain.RecordedExercise;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.RecordedSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Copies a training day into a session at start.
 *
 * <p>This is where docs/31 items 17 and 18 are actually carried out. Everything the plan
 * contributes is taken by value: the block structure, the exercise names and measurement types, and
 * the planned weight and repetitions of each set. The sets arrive with no steps, because nothing
 * has been performed yet — the steps are the fact and appear only when somebody does the work.
 */
final class PlanSnapshotCopier {

    private PlanSnapshotCopier() {
    }

    static RecordedSession toRecordedSession(PlanDaySnapshot snapshot) {
        List<RecordedBlock> blocks = new ArrayList<>(snapshot.blocks().size());
        for (PlanBlockSnapshot block : snapshot.blocks()) {
            List<RecordedExercise> exercises = new ArrayList<>(block.exercises().size());
            for (PlanExerciseSnapshot exercise : block.exercises()) {
                exercises.add(new RecordedExercise(
                        exercise.exerciseId(), exercise.note(), false, plannedSets(exercise)));
            }
            blocks.add(new RecordedBlock(
                    block.type(), block.rounds(), block.restAfterRoundSec(), exercises));
        }
        return new RecordedSession(snapshot.dayName(), null, blocks);
    }

    /**
     * The identities the plan already resolved. Taking them from the snapshot rather than looking
     * them up again keeps the copy consistent with what the person saw when they pressed start.
     */
    static Map<UUID, ExerciseIdentity> identities(PlanDaySnapshot snapshot) {
        Map<UUID, ExerciseIdentity> identities = new HashMap<>();
        for (PlanBlockSnapshot block : snapshot.blocks()) {
            for (PlanExerciseSnapshot exercise : block.exercises()) {
                identities.putIfAbsent(
                        exercise.exerciseId(),
                        new ExerciseIdentity(exercise.exerciseName(), exercise.measurementType()));
            }
        }
        return Map.copyOf(identities);
    }

    private static List<RecordedSet> plannedSets(PlanExerciseSnapshot exercise) {
        List<PlanSetSnapshot> planned = exercise.sets();
        List<RecordedSet> sets = new ArrayList<>(planned.size());
        for (PlanSetSnapshot set : planned) {
            PlanStepSnapshot opening = set.steps().isEmpty() ? null : set.steps().getFirst();
            sets.add(new RecordedSet(
                    set.orderIndex() + 1,
                    set.purpose(),
                    set.technique(),
                    set.toFailure(),
                    set.forcedReps(),
                    set.cheating(),
                    null,
                    null,
                    null,
                    opening == null ? null : opening.weightKg(),
                    plannedReps(opening),
                    List.of()));
        }
        return sets;
    }

    /**
     * A plan may hold a range. The workout screen prefills one number, and the upper bound is the
     * target the person is aiming at.
     */
    private static @Nullable Integer plannedReps(@Nullable PlanStepSnapshot step) {
        if (step == null) {
            return null;
        }
        return step.repsMax() != null ? step.repsMax() : step.repsMin();
    }
}
