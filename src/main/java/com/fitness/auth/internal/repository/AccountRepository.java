package com.fitness.auth.internal.repository;

import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
}
