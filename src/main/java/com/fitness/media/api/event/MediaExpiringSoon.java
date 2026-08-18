package com.fitness.media.api.event;

import com.fitness.media.api.MediaPurpose;
import java.time.Instant;
import java.util.UUID;

/**
 * docs/11 §11.3: the client is told a week before a video goes.
 *
 * <p>Published, not sent. This module has no idea how anybody is reached — {@code notification} owns
 * channels and wording, and until it exists nobody listens. Publishing anyway is what makes adding
 * that module a subscription rather than an archaeology exercise.
 */
public record MediaExpiringSoon(
        UUID eventId,
        UUID mediaFileId,
        UUID ownerUserId,
        MediaPurpose purpose,
        Instant expiresAt,
        Instant occurredAt) {
}
