package com.fitness.media.internal.domain;

import com.fitness.media.api.MediaPurpose;
import java.util.UUID;

/**
 * Where a file sits in the bucket.
 *
 * <p>Generated here, never accepted from a caller. A caller-supplied key is a caller-chosen path,
 * and the first person to try {@code ../} in one will not be doing it by accident.
 *
 * <p>Laid out owner-first so that deleting an account, or auditing what one person is costing, is a
 * prefix listing rather than a scan of the whole bucket.
 */
final class StorageKeys {

    private StorageKeys() {
    }

    static String forFile(UUID ownerUserId, MediaPurpose purpose, UUID mediaFileId) {
        return "%s/%s/%s".formatted(ownerUserId, folder(purpose), mediaFileId);
    }

    /**
     * Exhaustive with no {@code default}: a fifth purpose must not compile until somebody has decided
     * where its files live.
     */
    private static String folder(MediaPurpose purpose) {
        return switch (purpose) {
            case PROFILE_PHOTO -> "profile";
            case EXERCISE_IMAGE -> "exercise";
            case MESSAGE_IMAGE -> "message";
            case WORKOUT_VIDEO -> "video";
        };
    }

}
