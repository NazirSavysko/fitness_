package com.fitness.media.api;

/**
 * The answer to a confirmation, as a value rather than an exception.
 *
 * <p>Each refusal is a different thing for the caller to say to the person holding the phone —
 * "that file is bigger than you told us" and "storage is down, try again" are not the same news —
 * so the reason is typed and every caller maps it to its own error code exhaustively.
 */
public sealed interface MediaConfirmation {

    record Confirmed(MediaFileSummary file) implements MediaConfirmation {
    }

    record Rejected(Reason reason, String detail) implements MediaConfirmation {
    }

    /** Already confirmed. Re-confirming is not an error: a client that retries gets the same yes. */
    record AlreadyConfirmed(MediaFileSummary file) implements MediaConfirmation {
    }

    enum Reason {

        /** No such file, or it is not this person's. The two are one answer on purpose. */
        NOT_FOUND,
        /** The link was issued but nothing was ever uploaded to it. */
        OBJECT_MISSING,
        /** Storage reports a size other than the one the client declared. */
        SIZE_MISMATCH,
        /**
         * The stored object's duration is longer than the allowance, or could not be established at
         * all. Both refuse: a video whose length is unknown is a video that might be an hour long.
         */
        DURATION_UNVERIFIED,
        /** The record is already terminal; there is nothing left to confirm. */
        ALREADY_DELETED,
        /** Storage could not be reached. Nothing was decided; the client may try again. */
        STORAGE_UNAVAILABLE
    }
}
