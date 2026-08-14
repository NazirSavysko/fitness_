package com.fitness.auth.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record CurrentUser(
        UUID userId,
        @Nullable String email,
        boolean emailVerified,
        Set<ApplicationRole> roles) {

    public CurrentUser {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(roles, "roles");
        email = email == null || email.isBlank() ? null : email;
        roles = roles.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }

    public boolean hasRole(ApplicationRole role) {
        return roles.contains(role);
    }
}
