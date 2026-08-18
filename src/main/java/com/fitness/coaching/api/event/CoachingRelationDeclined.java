package com.fitness.coaching.api.event;

import com.fitness.coaching.api.RelationStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * docs/21 §21.7: a request that will never become a collaboration.
 *
 * <p>One event for three endings rather than three events, because the only thing that differs is
 * the word in the message. {@code outcome} is {@code DECLINED}, {@code CANCELLED} or {@code EXPIRED};
 * anything else is a programming error and is rejected here rather than rendered as an empty
 * sentence in somebody's inbox.
 */
public record CoachingRelationDeclined(
        UUID eventId,
        UUID relationId,
        UUID trainerUserId,
        UUID clientUserId,
        RelationStatus outcome,
        Instant occurredAt) {

    public CoachingRelationDeclined {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(relationId, "relationId");
        Objects.requireNonNull(trainerUserId, "trainerUserId");
        Objects.requireNonNull(clientUserId, "clientUserId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (outcome != RelationStatus.DECLINED
                && outcome != RelationStatus.CANCELLED
                && outcome != RelationStatus.EXPIRED) {
            throw new IllegalArgumentException(
                    "A request ends as DECLINED, CANCELLED or EXPIRED, not " + outcome);
        }
    }
}
