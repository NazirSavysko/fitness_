package com.fitness.auth.api;

import java.util.Optional;
import java.util.UUID;

/** The whole of what {@code auth} exposes. Everything added here becomes permanent. */
public interface AuthFacade {

    Optional<AccountSummary> findById(UUID accountId);

    boolean hasRole(UUID accountId, ApplicationRole role);

    void grantTrainerRole(UUID accountId);

    void revokeTrainerRole(UUID accountId);

    void block(UUID accountId, String reason);

    void unblock(UUID accountId);
}
