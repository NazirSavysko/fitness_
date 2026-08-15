package com.fitness.exercise.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.fitness.exercise.api.MeasurementType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExerciseSubmissionTest {

    @Test
    void onlyPendingSubmissionCanBeReviewedOrWithdrawn() {
        Instant now = Instant.parse("2026-08-14T10:00:00Z");
        UUID owner = UUID.randomUUID();
        MuscleGroup muscle = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
        Exercise personal = Exercise.personal(
                UUID.randomUUID(), owner, "en", new ExerciseName("Personal press"), muscle,
                MeasurementType.WEIGHT_REPS, now);
        ExerciseSubmission submission = new ExerciseSubmission(
                UUID.randomUUID(), personal, owner, now);

        submission.withdraw(owner, now.plusSeconds(1));

        assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.WITHDRAWN);
        assertThatIllegalStateException().isThrownBy(() ->
                submission.withdraw(owner, now.plusSeconds(2)));
    }
}
