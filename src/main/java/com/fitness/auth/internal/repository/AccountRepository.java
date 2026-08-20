package com.fitness.auth.internal.repository;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {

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

    /**
     * The administration account list of docs/13 §13.1.
     *
     * <p>Every filter is optional and a {@code null} parameter means "do not filter on it", which
     * is what keeps this one query instead of a specification builder nobody can read. The address
     * column is {@code citext}, so {@code LIKE} is already case-insensitive and the fragment is
     * matched as it was typed.
     *
     * <p>{@code userIds} is the name search arriving from {@code admin}: this module has no idea
     * what a name is, so {@code user} resolves the fragment to identifiers and they come in here.
     */
    @Query("""
            SELECT account
              FROM Account account
             WHERE (:emailFragment IS NULL
                    OR account.email LIKE CONCAT('%', :emailFragment, '%')
                    OR (:userIds IS NOT NULL AND account.id IN :userIds))
               AND (:status IS NULL OR account.status = :status)
               AND (:role IS NULL OR :role MEMBER OF account.roles)
               AND (:registeredFrom IS NULL OR account.createdAt >= :registeredFrom)
               AND (:registeredTo IS NULL OR account.createdAt <= :registeredTo)
               AND (:activeSince IS NULL OR EXISTS (
                       SELECT 1 FROM AuthSession session
                        WHERE session.accountId = account.id
                          AND session.createdAt >= :activeSince))
             ORDER BY account.createdAt DESC, account.id ASC
            """)
    Page<Account> search(
            @Param("emailFragment") @Nullable String emailFragment,
            @Param("userIds") @Nullable Collection<UUID> userIds,
            @Param("role") @Nullable ApplicationRole role,
            @Param("status") @Nullable AccountStatus status,
            @Param("registeredFrom") @Nullable Instant registeredFrom,
            @Param("registeredTo") @Nullable Instant registeredTo,
            @Param("activeSince") @Nullable Instant activeSince,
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
