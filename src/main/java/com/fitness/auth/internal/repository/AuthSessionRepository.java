package com.fitness.auth.internal.repository;

import com.fitness.auth.internal.domain.AuthSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    List<AuthSession> findByAccountIdAndRevokedAtIsNullOrderByLastUsedAtDesc(UUID accountId);

    Optional<AuthSession> findByIdAndAccountId(UUID id, UUID accountId);

    @Modifying
    @Query("""
            update AuthSession session
               set session.revokedAt = :now
             where session.accountId = :accountId
               and session.revokedAt is null
            """)
    int revokeAll(@Param("accountId") UUID accountId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update AuthSession session
               set session.revokedAt = :now
             where session.accountId = :accountId
               and session.id <> :keptSessionId
               and session.revokedAt is null
            """)
    int revokeAllExcept(
            @Param("accountId") UUID accountId,
            @Param("keptSessionId") UUID keptSessionId,
            @Param("now") Instant now);
}
