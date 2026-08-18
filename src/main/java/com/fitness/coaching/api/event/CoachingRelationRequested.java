package com.fitness.coaching.api.event;

import com.fitness.coaching.api.RequestedBy;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * docs/21 §21.7: somebody has asked to work with somebody else, and the other side has to be told.
 *
 * <p>Carries both parties and which way round the request goes, because the recipient is whoever did
 * not send it — {@code notification} must be able to render the message without asking this module
 * anything (docs/12 §12.4).
 *
 * @param direction who opened the conversation, which decides who may accept and who may cancel
 */
public record CoachingRelationRequested(
        UUID eventId,
        UUID relationId,
        UUID senderId,
        UUID recipientId,
        RequestedBy direction,
        @Nullable String message,
        Instant occurredAt) {

    public CoachingRelationRequested {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(relationId, "relationId");
        Objects.requireNonNull(senderId, "senderId");
        Objects.requireNonNull(recipientId, "recipientId");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
