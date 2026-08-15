package com.fitness.auth.internal.repository;

import com.fitness.auth.internal.domain.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(byte[] tokenHash);

    /**
     * Claims a token for rotation. The {@code used_at is null} predicate is what makes two parallel
     * refreshes with the same token resolve to exactly one winner: the loser updates zero rows and
     * is treated as a replay.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken token
               set token.usedAt = :now
             where token.id = :id
               and token.usedAt is null
            """)
    int markUsed(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("""
            update RefreshToken token
               set token.usedAt = :now
             where token.sessionId = :sessionId
               and token.usedAt is null
            """)
    int markAllUsedForSession(@Param("sessionId") UUID sessionId, @Param("now") Instant now);
}
