package com.fitness.chat.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published on every message. Nobody listens yet — {@code notification} does not exist — and it is
 * published anyway, because the alternative is finding every write path again later and hoping none
 * was missed.
 */
public record MessageSent(
        UUID eventId,
        UUID conversationId,
        UUID messageId,
        UUID senderUserId,
        UUID recipientUserId,
        Instant occurredAt) {
}
