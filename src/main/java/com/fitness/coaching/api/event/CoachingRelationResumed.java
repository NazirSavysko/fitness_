package com.fitness.coaching.api.event;

import java.time.Instant;
import java.util.UUID;

/** docs/21 §21.2. The block was lifted and everything the suspension took away comes back. */
public record CoachingRelationResumed(
        UUID eventId, UUID relationId, UUID trainerUserId, UUID clientUserId, Instant occurredAt) {
}
