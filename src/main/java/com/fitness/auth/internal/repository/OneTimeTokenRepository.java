package com.fitness.auth.internal.repository;

import com.fitness.auth.internal.domain.OneTimeToken;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, UUID> {

    Optional<OneTimeToken> findByTokenHashAndPurpose(byte[] tokenHash, OneTimeTokenPurpose purpose);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update OneTimeToken token
               set token.usedAt = :now
             where token.id = :id
               and token.usedAt is null
            """)
    int markUsed(@Param("id") UUID id, @Param("now") Instant now);

    /** Issuing a new link of the same kind puts out the previous one. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update OneTimeToken token
               set token.usedAt = :now
             where token.accountId = :accountId
               and token.purpose = :purpose
               and token.usedAt is null
            """)
    int invalidateOutstanding(
            @Param("accountId") UUID accountId,
            @Param("purpose") OneTimeTokenPurpose purpose,
            @Param("now") Instant now);

    int countByAccountIdAndPurposeAndCreatedAtAfter(
            UUID accountId, OneTimeTokenPurpose purpose, Instant createdAfter);
}
