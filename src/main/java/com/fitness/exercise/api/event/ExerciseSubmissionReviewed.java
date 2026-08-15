package com.fitness.exercise.api.event;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseSubmissionReviewed(
        UUID eventId,
        UUID submissionId,
        UUID sourceExerciseId,
        UUID authorUserId,
        String outcome,
        @Nullable UUID commonExerciseId,
        Instant occurredAt
) {
}
