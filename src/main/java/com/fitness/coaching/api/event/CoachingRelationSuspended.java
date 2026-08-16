package com.fitness.coaching.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * docs/21 §21.2. A block suspends a relationship instead of ending it, because a block is often
 * temporary and often a mistake, and severing a trainer from a dozen clients is too expensive to
 * undo. While it lasts the client manages their own programmes again.
 */
public record CoachingRelationSuspended(
        UUID eventId, UUID relationId, UUID trainerUserId, UUID clientUserId, Instant occurredAt) {
}
