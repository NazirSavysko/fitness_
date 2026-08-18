package com.fitness.media.api;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the caller says it is about to upload.
 *
 * <p>All of it is a claim, and this module treats it as one. The values are checked against the
 * configured limits before a link is issued, signed into that link so they cannot be swapped, and
 * checked again against the store's own metadata at confirmation.
 *
 * @param durationSec required for a video, meaningless for an image
 */
public record MediaUploadRequest(
        MediaPurpose purpose,
        String contentType,
        long sizeBytes,
        @Nullable Integer durationSec
) {

    public MediaUploadRequest {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(contentType, "contentType");
        contentType = contentType.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public static MediaUploadRequest image(MediaPurpose purpose, String contentType, long sizeBytes) {
        return new MediaUploadRequest(purpose, contentType, sizeBytes, null);
    }

    public static MediaUploadRequest video(String contentType, long sizeBytes, int durationSec) {
        return new MediaUploadRequest(MediaPurpose.WORKOUT_VIDEO, contentType, sizeBytes, durationSec);
    }
}
