package com.fitness.auth.internal.repository;

import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository
        extends JpaRepository<Account, UUID>, JpaSpecificationExecutor<Account> {

    Optional<Account> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Accounts whose grace period from docs/03 §3.2 has run out, oldest request first so a backlog
     * drains in the order people asked.
     */
    @Query("""
            SELECT account.id
              FROM Account account
             WHERE account.status = :status
               AND account.deletionRequestedAt IS NOT NULL
               AND account.deletionRequestedAt <= :cutoff
             ORDER BY account.deletionRequestedAt ASC, account.id ASC
            """)
    List<UUID> findIdsAwaitingFinalDeletion(
            @Param("status") AccountStatus status,
            @Param("cutoff") Instant cutoff,
            Pageable pageable);

    /** How many accounts hold each role. One row per role that anybody holds. */
    @Query("""
            SELECT role, COUNT(account)
              FROM Account account
              JOIN account.roles role
             GROUP BY role
            """)
    List<Object[]> countByRole();

    @Query("""
            SELECT account.status, COUNT(account)
              FROM Account account
             GROUP BY account.status
            """)
    List<Object[]> countByStatus();

    /** How many people have signed in since a moment — the "active" of docs/13 §13.1. */
    @Query("""
            SELECT COUNT(DISTINCT session.accountId)
              FROM AuthSession session
             WHERE session.createdAt >= :since
            """)
    long countActiveSince(@Param("since") Instant since);

    /**
     * When each of these accounts was last signed into.
     *
     * <p>One query for a whole page rather than one per row: the account list shows twenty of them
     * and a lazy lookup per row is how a list page becomes a timeout.
     */
    @Query("""
            SELECT session.accountId, MAX(session.createdAt)
              FROM AuthSession session
             WHERE session.accountId IN :accountIds
             GROUP BY session.accountId
            """)
    List<Object[]> lastLoginOf(@Param("accountIds") Collection<UUID> accountIds);
}
