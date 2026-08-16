package com.fitness.coaching.api.event;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * docs/21 §21.3. {@code plan} hands the programme back to the client, {@code chat} closes the
 * trainer's access, {@code notification} tells both sides.
 *
 * @param endedBy who ended it, or {@code null} when it was ended by account deletion rather than by
 *                a person
 */
public record CoachingRelationEnded(
        UUID eventId,
        UUID relationId,
        UUID trainerUserId,
        UUID clientUserId,
        @Nullable UUID endedBy,
        Instant occurredAt) {
}
