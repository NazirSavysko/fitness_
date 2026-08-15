package com.fitness.auth.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** What other modules may know about an account. Nothing from a profile appears here. */
public record AccountSummary(
        UUID id,
        String email,
        boolean emailVerified,
        Set<ApplicationRole> roles,
        AccountState status
) {

    public AccountSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(status, "status");
        roles = roles.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }
}
