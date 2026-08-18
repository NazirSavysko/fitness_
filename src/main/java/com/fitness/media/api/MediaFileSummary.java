package com.fitness.media.api;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One file as another module sees it. No storage key and no link: docs/11 §11.4 says other modules
 * keep the identifier and never a path, and a summary carrying the key would be the first step
 * towards one of them building its own URL.
 */
public record MediaFileSummary(
        UUID id,
        UUID ownerUserId,
        MediaPurpose purpose,
        MediaStatus status,
        String contentType,
        long sizeBytes,
        @Nullable Integer durationSec,
        @Nullable Instant uploadedAt,
        @Nullable Instant expiresAt,
        @Nullable Instant deletedAt
) {
}
