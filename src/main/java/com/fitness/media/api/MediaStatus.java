package com.fitness.media.api;

/**
 * The lifecycle of docs/14 §14.5.
 *
 * <pre>
 * PENDING_UPLOAD ──confirmed──────────> UPLOADED
 * PENDING_UPLOAD ──24 hours passed────> DELETED
 * UPLOADED       ──owner deleted──────> DELETED
 * UPLOADED       ──retention expired──> DELETED
 * </pre>
 *
 * <p>{@code DELETED} is terminal and the row is kept. The session has to be able to show "video
 * deleted" where the player was (docs/11 §11.3), and it cannot do that from a row that is gone.
 */
public enum MediaStatus {

    PENDING_UPLOAD,
    UPLOADED,
    DELETED;

    public boolean terminal() {
        return this == DELETED;
    }
}
