package com.fitness.exercise.api.event;

import java.time.Instant;
import java.util.UUID;

public record ExerciseSubmissionCreated(
        UUID eventId,
        UUID submissionId,
        UUID exerciseId,
        UUID authorUserId,
        Instant occurredAt
) {
}
