package com.fitness.coaching.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * docs/21 §21.4. {@code plan} takes the client's editing rights away, {@code chat} opens the
 * dialogue, {@code notification} tells both sides. None of that is known here.
 */
public record CoachingRelationEstablished(
        UUID eventId, UUID relationId, UUID trainerUserId, UUID clientUserId, Instant occurredAt) {
}
