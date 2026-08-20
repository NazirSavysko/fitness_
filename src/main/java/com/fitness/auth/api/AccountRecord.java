package com.fitness.auth.api;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What an administrator may know about an account (docs/13 §13.1).
 *
 * <p>Wider than {@link AccountSummary}, which every module can see, and narrower than the entity.
 * The three extra fields are the ones the account card asks for and nobody else has any business
 * with: when the account was created, when it was last signed into, and why it was blocked.
 *
 * <p>There is no password hash here, no token, and no session. An administrator inspects accounts;
 * they do not use them.
 */
public record AccountRecord(
        UUID id,
        String email,
        boolean emailVerified,
        Set<ApplicationRole> roles,
        AccountState status,
        Instant registeredAt,
        @Nullable Instant lastLoginAt,
        @Nullable String blockedReason
) {

    public AccountRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(registeredAt, "registeredAt");
        roles = roles.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }
}
