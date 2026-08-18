package com.fitness.workout.spi;

import java.time.Instant;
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

    /**
     * Confirms that the client finished pushing the file straight to storage.
     *
     * <p>False when storage disagrees with what the client claimed: nothing was uploaded, the size is
     * not the declared one, or the length could not be established. The set keeps no video in that
     * case, which is the point — a set showing a player over a file that is not there is worse than a
     * set with no player.
     */
    boolean markUploaded(UUID mediaFileId, UUID ownerUserId);

    /**
     * A short-lived link to watch the video, issued only after this module has decided the caller may
     * see it. Empty when the file is gone — docs/11 §11.3 has the session say "video deleted" rather
     * than offer a broken player.
     */
    Optional<MediaViewLink> viewLink(UUID mediaFileId, UUID ownerUserId);

    /**
     * How many videos this person has had stored since an instant, for the monthly allowance of
     * docs/11 §11.3. Asked of storage rather than counted here, because the limit exists to bound
     * what is billed.
     */
    long countVideosSince(UUID ownerUserId, Instant since);

    void delete(UUID mediaFileId, UUID ownerUserId);

    /** What the client says it is about to upload, checked by storage before a link is issued. */
    record VideoUploadRequest(String contentType, long sizeBytes, int durationSec) {
    }

    /** A short-lived direct-to-storage link; the application server never carries the bytes. */
    record MediaUploadTicket(UUID mediaFileId, String uploadUrl, Instant expiresAt) {
    }

    /** A short-lived link to watch one video. Never a permanent URL. */
    record MediaViewLink(String url, Instant expiresAt) {
    }
}
