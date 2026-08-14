package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AccountDeleted(UUID eventId, UUID userId, Instant occurredAt) {

    public AccountDeleted {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
