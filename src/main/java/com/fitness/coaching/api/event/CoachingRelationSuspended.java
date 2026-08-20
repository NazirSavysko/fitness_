package com.fitness.coaching.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * docs/21 §21.2. A block suspends a relationship instead of ending it, because a block is often
 * temporary and often a mistake, and severing a trainer from a dozen clients is too expensive to
 * undo. While it lasts the client manages their own programmes again.
 *
 * @param suspendedUserId the account whose block caused this, which is the one thing the other side
 *                        has to be told and the one thing the pair of identifiers does not say.
 *                        docs/12 §12.1 has a notification for "the trainer is temporarily
 *                        unavailable" and none for the reverse, so without this field a listener
 *                        would have to ask {@code coaching} which half was blocked — and docs/12
 *                        §12.4 forbids exactly that
 */
public record CoachingRelationSuspended(
        UUID eventId,
        UUID relationId,
        UUID trainerUserId,
        UUID clientUserId,
        UUID suspendedUserId,
        Instant occurredAt) {

    public CoachingRelationSuspended {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(relationId, "relationId");
        Objects.requireNonNull(trainerUserId, "trainerUserId");
        Objects.requireNonNull(clientUserId, "clientUserId");
        Objects.requireNonNull(suspendedUserId, "suspendedUserId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (!suspendedUserId.equals(trainerUserId) && !suspendedUserId.equals(clientUserId)) {
            throw new IllegalArgumentException(
                    "The suspended account must be one of the two parties to the relationship");
        }
    }
}
