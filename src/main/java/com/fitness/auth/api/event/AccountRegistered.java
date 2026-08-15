package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AccountRegistered(UUID eventId, UUID accountId, String email, String verificationToken, Instant occurredAt) {

    public AccountRegistered {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
