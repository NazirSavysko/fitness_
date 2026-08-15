package com.fitness.auth.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A refresh token as we store it: the SHA-256 hash of the value, never the value itself. The raw
 * token exists only in the response and in the client's cookie.
 */
@Getter
@Entity
@Table(schema = "auth_data", name = "auth_refresh_token")
public class RefreshToken {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private byte[] tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Nullable
    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RefreshToken() {
    }

    public static RefreshToken issue(UUID id, UUID sessionId, byte[] tokenHash, Instant now, Instant expiresAt) {
        RefreshToken token = new RefreshToken();
        token.id = Objects.requireNonNull(id, "id");
        token.sessionId = Objects.requireNonNull(sessionId, "sessionId");
        token.tokenHash = requireHash(tokenHash);
        token.createdAt = Objects.requireNonNull(now, "now");
        token.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("A refresh token must expire in the future");
        }
        return token;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public byte[] getTokenHash() {
        return tokenHash.clone();
    }

    private static byte[] requireHash(byte[] hash) {
        Objects.requireNonNull(hash, "tokenHash");
        if (hash.length != 32) {
            throw new IllegalArgumentException("A refresh token hash must be 32 bytes of SHA-256");
        }
        return hash.clone();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof RefreshToken token && id != null && id.equals(token.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "RefreshToken{id=" + id + ", used=" + (usedAt != null) + "}";
    }
}
