package com.fitness.chat.api.event;

import java.time.Instant;
import java.util.UUID;

/** A comment attached to one video, which docs/09 §9.4 shows in the row of the set it belongs to. */
public record VideoCommented(
        UUID eventId,
        UUID commentId,
        UUID workoutVideoId,
        UUID trainerUserId,
        UUID clientUserId,
        Instant occurredAt) {
}
