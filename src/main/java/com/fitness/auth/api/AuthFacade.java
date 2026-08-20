package com.fitness.auth.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** The whole of what {@code auth} exposes. Everything added here becomes permanent. */
public interface AuthFacade {

    Optional<AccountSummary> findById(UUID accountId);

    boolean hasRole(UUID accountId, ApplicationRole role);

    void grantTrainerRole(UUID accountId);

    void revokeTrainerRole(UUID accountId);

    void block(UUID accountId, String reason);

    void unblock(UUID accountId);

    /**
     * Undoes a deletion request inside the grace period of docs/03 §3.2.
     *
     * <p>Here rather than on the endpoint because docs/13 §13.1 gives the action to an
     * administrator and docs/20 §20.3 keeps the transition in the module that owns the account.
     */
    void cancelDeletion(UUID accountId);

    /**
     * One account, with the three fields the administration card needs beyond
     * {@link AccountSummary}: when it was created, when it was last signed into, and why it was
     * blocked (docs/13 §13.1).
     */
    Optional<AccountRecord> findAccount(UUID accountId);

    /** The account list of docs/13 §13.1, filtered and paginated. Never unpaginated. */
    Page<AccountRecord> searchAccounts(AccountQuery query, Pageable pageable);

    /**
     * The account counts of the metrics page (docs/13 §13.1).
     *
     * <p>An aggregate over this module's tables, computed here. {@code admin} may read across
     * modules but not across their tables, so every number on that page arrives as a number.
     */
    AccountStatistics statistics(Instant activeSince7Days, Instant activeSince30Days);
}
