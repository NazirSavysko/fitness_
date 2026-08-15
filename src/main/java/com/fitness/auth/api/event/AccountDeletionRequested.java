package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AccountDeletionRequested(UUID eventId, UUID accountId, Instant occurredAt) {

    public AccountDeletionRequested {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
