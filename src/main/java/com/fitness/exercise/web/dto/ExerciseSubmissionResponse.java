package com.fitness.exercise.web.dto;

import com.fitness.exercise.internal.domain.SubmissionStatus;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseSubmissionResponse(
        UUID id,
        UUID exerciseId,
        UUID authorUserId,
        SubmissionStatus status,
        @Nullable UUID reviewedBy,
        @Nullable Instant reviewedAt,
        @Nullable String rejectionReason,
        @Nullable UUID commonExerciseId,
        Instant createdAt,
        long version
) {
}
