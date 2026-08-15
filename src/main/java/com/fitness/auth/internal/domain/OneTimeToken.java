package com.fitness.auth.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/** A single-use link for email verification or password reset, stored as a SHA-256 hash. */
@Getter
@Entity
@Table(schema = "auth_data", name = "auth_one_time_token")
public class OneTimeToken {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 24, updatable = false)
    private OneTimeTokenPurpose purpose;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private byte[] tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Nullable
    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OneTimeToken() {
    }

    public static OneTimeToken issue(
            UUID id,
            UUID accountId,
            OneTimeTokenPurpose purpose,
            byte[] tokenHash,
            Instant now,
            Instant expiresAt) {
        OneTimeToken token = new OneTimeToken();
        token.id = Objects.requireNonNull(id, "id");
        token.accountId = Objects.requireNonNull(accountId, "accountId");
        token.purpose = Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(tokenHash, "tokenHash");
        if (tokenHash.length != 32) {
            throw new IllegalArgumentException("A one-time token hash must be 32 bytes of SHA-256");
        }
        token.tokenHash = tokenHash.clone();
        token.createdAt = Objects.requireNonNull(now, "now");
        token.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("A one-time token must expire in the future");
        }
        return token;
    }

    public boolean isUsable(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }

    public byte[] getTokenHash() {
        return tokenHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof OneTimeToken token && id != null && id.equals(token.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "OneTimeToken{id=" + id + ", purpose=" + purpose + ", used=" + (usedAt != null) + "}";
    }
}
