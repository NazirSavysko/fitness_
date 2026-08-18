package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.exercise.spi.ExerciseUsageSource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * docs/04 §4.7. The catalogue refuses to delete an exercise anything uses, and it now knows what
 * that something is.
 *
 * <p>The port had a single implementation, in {@code workout}, so it answered for recorded sessions
 * only. An exercise planned in a programme was invisible from {@code exercise}, which sits below
 * {@code plan}: the delete was refused by a foreign key and reported to the person as a bare
 * conflict. These assertions fail against that arrangement — a programme-only user reported no use
 * at all.
 */
class ExerciseUsageTest {

    private static final UUID EXERCISE_ID = UUID.randomUUID();

    @Test
    @DisplayName("Use in a programme is reported, and named as a programme")
    void programmeUseIsVisible() {
        ExerciseUsage usage = new ExerciseUsage(List.of(
                port(ExerciseUsageSource.RECORDED_SESSION, false),
                port(ExerciseUsageSource.TRAINING_PROGRAMME, true)));

        assertThat(usage.isUsedAnywhere(EXERCISE_ID)).isTrue();
        assertThat(usage.sourcesUsing(EXERCISE_ID))
                .containsExactly(ExerciseUsageSource.TRAINING_PROGRAMME);
    }

    @Test
    @DisplayName("Use in a recorded session is reported, and named as a session")
    void sessionUseIsVisible() {
        ExerciseUsage usage = new ExerciseUsage(List.of(
                port(ExerciseUsageSource.RECORDED_SESSION, true),
                port(ExerciseUsageSource.TRAINING_PROGRAMME, false)));

        assertThat(usage.sourcesUsing(EXERCISE_ID))
                .containsExactly(ExerciseUsageSource.RECORDED_SESSION);
    }

    @Test
    @DisplayName("Both holders are named, not just the first one to answer")
    void everyPortIsAsked() {
        ExerciseUsage usage = new ExerciseUsage(List.of(
                port(ExerciseUsageSource.RECORDED_SESSION, true),
                port(ExerciseUsageSource.TRAINING_PROGRAMME, true)));

        assertThat(usage.sourcesUsing(EXERCISE_ID)).containsExactlyInAnyOrder(
                ExerciseUsageSource.RECORDED_SESSION, ExerciseUsageSource.TRAINING_PROGRAMME);
    }

    @Test
    @DisplayName("An exercise nothing refers to is free to be deleted")
    void unusedExerciseHasNoSources() {
        ExerciseUsage usage = new ExerciseUsage(List.of(
                port(ExerciseUsageSource.RECORDED_SESSION, false),
                port(ExerciseUsageSource.TRAINING_PROGRAMME, false)));

        assertThat(usage.isUsedAnywhere(EXERCISE_ID)).isFalse();
        assertThat(usage.sourcesUsing(EXERCISE_ID)).isEmpty();
    }

    /** The sentence a person reads has to say which of the two it was. */
    @Test
    @DisplayName("The refusal names what is holding the exercise")
    void refusalNamesTheHolder() {
        assertThat(ExerciseUsageReport.refusal(java.util.Set.of(
                ExerciseUsageSource.TRAINING_PROGRAMME)))
                .contains("used in a programme");
        assertThat(ExerciseUsageReport.refusal(java.util.Set.of(
                ExerciseUsageSource.RECORDED_SESSION)))
                .contains("recorded in a workout");
        assertThat(ExerciseUsageReport.refusal(java.util.Set.of(
                ExerciseUsageSource.RECORDED_SESSION, ExerciseUsageSource.TRAINING_PROGRAMME)))
                .contains("programme").contains("workout");
        assertThat(ExerciseUsageReport.refusal(java.util.Set.of()))
                .isEqualTo("A referenced exercise can only be hidden");
    }

    private static ExerciseUsagePort port(ExerciseUsageSource source, boolean used) {
        return new ExerciseUsagePort() {
            @Override
            public ExerciseUsageSource source() {
                return source;
            }

            @Override
            public boolean isUsed(UUID exerciseId) {
                return used;
            }
        };
    }
}
