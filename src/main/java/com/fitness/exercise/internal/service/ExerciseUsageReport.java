package com.fitness.exercise.internal.service;

import com.fitness.exercise.spi.ExerciseUsageSource;
import java.util.Set;

/**
 * The sentence a person reads when their exercise refuses to be deleted.
 *
 * <p>docs/24 §24.2 has the client branch on the machine-readable code and never on this text, so the
 * code stays {@code EXERCISE_IN_USE} in every case. What changes is that the detail now says which
 * kind of thing is holding on, instead of leaving somebody to hunt through their programmes and
 * their history to find out.
 */
final class ExerciseUsageReport {

    private ExerciseUsageReport() {
    }

    static String refusal(Set<ExerciseUsageSource> sources) {
        boolean session = sources.contains(ExerciseUsageSource.RECORDED_SESSION);
        boolean programme = sources.contains(ExerciseUsageSource.TRAINING_PROGRAMME);
        if (session && programme) {
            return "This exercise is used in a programme and recorded in a workout, "
                    + "so it can only be hidden";
        }
        if (programme) {
            return "This exercise is used in a programme, so it can only be hidden";
        }
        if (session) {
            return "This exercise is recorded in a workout, so it can only be hidden";
        }
        // Referenced by something the usage ports do not answer for: a catalogue proposal, or
        // another exercise offering it as an alternative.
        return "A referenced exercise can only be hidden";
    }
}
