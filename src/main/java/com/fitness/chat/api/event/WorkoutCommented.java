package com.fitness.chat.api.event;

import java.time.Instant;
import java.util.UUID;

/** docs/10 §10.2: the client is told about a comment on their session, not left to find it. */
public record WorkoutCommented(
        UUID eventId,
        UUID commentId,
        UUID workoutSessionId,
        UUID trainerUserId,
        UUID clientUserId,
        Instant occurredAt) {
}
