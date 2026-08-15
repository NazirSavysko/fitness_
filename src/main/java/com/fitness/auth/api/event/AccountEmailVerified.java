package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AccountEmailVerified(UUID eventId, UUID accountId, Instant occurredAt) {

    public AccountEmailVerified {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
