package com.fitness.chat.spi;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * What {@code chat} needs from file storage, following docs/11 §11.4: ask for a link, let the client
 * push the bytes straight to storage, confirm afterwards.
 *
 * <p>{@code media} never learns what a conversation is. This module checks that the caller
 * participates in one and only then asks for a link — the same shape {@code workout} uses for
 * videos, minus the trainer check, which docs/11 §11.4 says images do not need.
 *
 * <p>Whether an upload finished is asked here rather than tracked locally. A second copy of that
 * state would be a second thing to keep in step with storage, and the interesting case — a ticket
 * nobody used — is exactly where the two would diverge.
 */
public interface MediaPort {

    /** Empty when storage refuses the file: wrong type, or too large. */
    Optional<MediaUploadTicket> requestImageUpload(UUID ownerUserId, ImageUploadRequest request);

    /** Confirms that the client finished pushing the file straight to storage. */
    boolean markUploaded(UUID mediaFileId, UUID ownerUserId);

    /**
     * Has this file actually arrived, and does it belong to this person? Checked before a message
     * carrying it is created, so a message is never delivered pointing at nothing.
     */
    boolean isUploaded(UUID mediaFileId, UUID ownerUserId);

    void delete(UUID mediaFileId, UUID ownerUserId);

    record ImageUploadRequest(String contentType, long sizeBytes) {
    }

    record MediaUploadTicket(UUID mediaFileId, String uploadUrl, Instant expiresAt) {
    }
}
