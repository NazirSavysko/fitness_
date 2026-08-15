package com.fitness.workout.spi;

import java.util.Optional;
import java.util.UUID;

/**
 * What {@code workout} needs from file storage.
 *
 * <p>The order of docs/11 §11.4 is deliberate: {@code workout} asks {@code coaching} about the
 * relationship and checks its own limits first, and only then comes here. {@code media} never
 * learns that trainers exist, which is what keeps {@code coaching → user → media → coaching} from
 * closing into a cycle.
 */
public interface MediaPort {

    /** Empty when storage refuses the file — wrong type, too large, too long. */
    Optional<MediaUploadTicket> requestVideoUpload(UUID ownerUserId, VideoUploadRequest request);

    /** Confirms that the client finished pushing the file straight to storage. */
    boolean markUploaded(UUID mediaFileId, UUID ownerUserId);

    void delete(UUID mediaFileId, UUID ownerUserId);

    /** What the client says it is about to upload, checked by storage before a link is issued. */
    record VideoUploadRequest(String contentType, long sizeBytes, int durationSec) {
    }

    /** A short-lived direct-to-storage link; the application server never carries the bytes. */
    record MediaUploadTicket(UUID mediaFileId, String uploadUrl, java.time.Instant expiresAt) {
    }
}
