package com.fitness.auth.internal.domain;

import com.fitness.auth.api.ApplicationRole;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * An account: who may sign in, with which password hash, holding which roles.
 *
 * <p>It deliberately knows nothing about a profile. A first name here would be the first crack in
 * the boundary between {@code auth} and {@code user}.
 */
@Getter
@Entity
@Table(schema = "auth_data", name = "auth_account")
public class Account {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private AccountStatus status;

    @Nullable
    @Column(name = "blocked_reason")
    private String blockedReason;

    @Nullable
    @Column(name = "deletion_requested_at")
    private Instant deletionRequestedAt;

    @Nullable
    @Column(name = "external_subject", updatable = false)
    private String externalSubject;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            schema = "auth_data",
            name = "auth_account_role",
            joinColumns = @JoinColumn(name = "account_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private Set<ApplicationRole> roles = EnumSet.noneOf(ApplicationRole.class);

    protected Account() {
    }

    private Account(UUID id, String email, String passwordHash, boolean emailVerified, Instant now) {
        this.id = Objects.requireNonNull(id, "id");
        this.email = normalizeEmail(email);
        this.passwordHash = requirePrefixedHash(passwordHash);
        this.emailVerified = emailVerified;
        this.status = emailVerified ? AccountStatus.ACTIVE : AccountStatus.PENDING_VERIFICATION;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
        this.roles.add(ApplicationRole.USER);
    }

    /** Registration always produces a plain {@code USER}; no request can ask for anything else. */
    public static Account register(UUID id, String email, String passwordHash, boolean emailVerified, Instant now) {
        return new Account(id, email, passwordHash, emailVerified, now);
    }

    public static String normalizeEmail(String email) {
        String candidate = Objects.requireNonNull(email, "email").strip().toLowerCase(Locale.ROOT);
        if (candidate.length() < 3 || candidate.length() > 254 || !candidate.contains("@")) {
            throw new IllegalArgumentException("Email address is invalid");
        }
        return candidate;
    }

    public void verifyEmail(Instant now) {
        if (emailVerified) {
            return;
        }
        emailVerified = true;
        if (status == AccountStatus.PENDING_VERIFICATION) {
            status = AccountStatus.ACTIVE;
        }
        touch(now);
    }

    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = requirePrefixedHash(newPasswordHash);
        touch(now);
    }

    public void grant(ApplicationRole role, Instant now) {
        if (roles.add(Objects.requireNonNull(role, "role"))) {
            touch(now);
        }
    }

    public void revoke(ApplicationRole role, Instant now) {
        if (role == ApplicationRole.USER) {
            throw new IllegalArgumentException("The USER role cannot be revoked");
        }
        if (roles.remove(role)) {
            touch(now);
        }
    }

    public void block(String reason, Instant now) {
        String candidate = Objects.requireNonNull(reason, "reason").strip();
        if (candidate.isEmpty() || candidate.length() > 500) {
            throw new IllegalArgumentException("A block reason of 1 to 500 characters is required");
        }
        status = AccountStatus.BLOCKED;
        blockedReason = candidate;
        touch(now);
    }

    public void unblock(Instant now) {
        if (status != AccountStatus.BLOCKED) {
            throw new IllegalStateException("Only a blocked account can be unblocked");
        }
        status = emailVerified ? AccountStatus.ACTIVE : AccountStatus.PENDING_VERIFICATION;
        blockedReason = null;
        touch(now);
    }

    public void requestDeletion(Instant now) {
        status = AccountStatus.DELETION_REQUESTED;
        deletionRequestedAt = now;
        blockedReason = null;
        touch(now);
    }

    /** {@code PENDING_VERIFICATION} may sign in; what it may then reach is decided by authorities. */
    public boolean canAuthenticate() {
        return status == AccountStatus.ACTIVE || status == AccountStatus.PENDING_VERIFICATION;
    }

    public Set<ApplicationRole> roles() {
        return Collections.unmodifiableSet(roles);
    }

    public long version() {
        return version == null ? 0L : version;
    }

    private void touch(Instant now) {
        updatedAt = Objects.requireNonNull(now, "now");
    }

    private static String requirePrefixedHash(String hash) {
        Objects.requireNonNull(hash, "passwordHash");
        if (!hash.startsWith("{") || hash.indexOf('}') < 2) {
            throw new IllegalArgumentException(
                    "The password hash must carry the encoder prefix, for example {bcrypt}");
        }
        return hash;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Account account && id != null && id.equals(account.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Account{id=" + id + ", status=" + status + ", emailVerified=" + emailVerified + "}";
    }
}
