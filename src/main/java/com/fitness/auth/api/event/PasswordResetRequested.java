package com.fitness.auth.api.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record PasswordResetRequested(UUID eventId, UUID accountId, String email, String resetToken, Instant occurredAt) {

    public PasswordResetRequested {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
