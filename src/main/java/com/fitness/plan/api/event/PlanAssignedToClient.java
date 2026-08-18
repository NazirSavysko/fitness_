package com.fitness.plan.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * docs/21 §21.7: a trainer has given a client a new programme, and the client is told.
 *
 * <p>The name travels with the event rather than being looked up later. docs/12 §12.4 requires a
 * notification to be renderable from its event alone, and by the time an email goes out the
 * programme may have been renamed — the message should say what was assigned, not what it is called
 * now.
 */
public record PlanAssignedToClient(
        UUID eventId,
        UUID planId,
        String planName,
        UUID clientUserId,
        UUID trainerUserId,
        Instant occurredAt) {

    public PlanAssignedToClient {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(planId, "planId");
        Objects.requireNonNull(planName, "planName");
        Objects.requireNonNull(clientUserId, "clientUserId");
        Objects.requireNonNull(trainerUserId, "trainerUserId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
