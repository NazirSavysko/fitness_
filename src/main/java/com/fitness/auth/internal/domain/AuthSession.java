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

/** One signed-in device. Revoking it invalidates every refresh token that belongs to it. */
@Getter
@Entity
@Table(schema = "auth_data", name = "auth_session")
public class AuthSession {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Nullable
    @Column(name = "ip_address", length = 45, updatable = false)
    private String ipAddress;

    @Nullable
    @Column(name = "user_agent", updatable = false)
    private String userAgent;

    @Nullable
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AuthSession() {
    }

    public static AuthSession start(
            UUID id,
            UUID accountId,
            @Nullable String ipAddress,
            @Nullable String userAgent,
            Instant now) {
        AuthSession session = new AuthSession();
        session.id = Objects.requireNonNull(id, "id");
        session.accountId = Objects.requireNonNull(accountId, "accountId");
        session.createdAt = Objects.requireNonNull(now, "now");
        session.lastUsedAt = now;
        session.ipAddress = trim(ipAddress, 45);
        session.userAgent = trim(userAgent, 512);
        return session;
    }

    public void touch(Instant now) {
        lastUsedAt = Objects.requireNonNull(now, "now");
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = Objects.requireNonNull(now, "now");
        }
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    private static @Nullable String trim(@Nullable String value, int limit) {
        if (value == null) {
            return null;
        }
        String candidate = value.strip();
        if (candidate.isEmpty()) {
            return null;
        }
        return candidate.length() <= limit ? candidate : candidate.substring(0, limit);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof AuthSession session && id != null && id.equals(session.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AuthSession{id=" + id + ", revoked=" + (revokedAt != null) + "}";
    }
}
