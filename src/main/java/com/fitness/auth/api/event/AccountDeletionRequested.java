package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Somebody asked to be deleted. docs/21 §21.1: {@code coaching} ends their collaborations, and the
 * person is told what happens next.
 *
 * @param erasesAt when the data actually goes — the end of the grace period of docs/03 §3.2.
 *                 Carried rather than recomputed by whoever writes the email: docs/12 §12.4 wants a
 *                 notification to render from its event alone, and a second copy of "thirty days"
 *                 in another module is a second copy that will be wrong after the first time this
 *                 changes
 */
public record AccountDeletionRequested(
        UUID eventId, UUID accountId, Instant erasesAt, Instant occurredAt) {

    public AccountDeletionRequested {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(erasesAt, "erasesAt");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
