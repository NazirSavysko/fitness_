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

    /**
     * docs/27 §27.8 specifies {@code citext}, so the database itself enforces case-insensitive
     * uniqueness rather than trusting every write to normalise first.
     *
     * <p>{@code columnDefinition} is what lets schema validation pass. PostgreSQL reports an
     * extension type over JDBC as {@code OTHER} rather than {@code VARCHAR}, and Hibernate falls back
     * to comparing the declared type <em>name</em> when the codes disagree — so the name has to be
     * stated, and the extension has to live somewhere the name is reported unqualified. The binding
     * stays an ordinary string, which is what makes {@code email = ?} work: {@code citext} compares
     * against text with its own operator.
     */
    @Column(name = "email", nullable = false, length = 254, columnDefinition = "citext")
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

    /** docs/14 §14.1: the address a deleted account leaves behind, which nobody can ever hold. */
    private static final String DELETED_EMAIL_DOMAIN = "@deleted.invalid";

    /**
     * Replaces the hash of an erased account. The prefix answers to no encoder, so it cannot match
     * any password rather than merely being hard to guess.
     */
    private static final String ERASED_PASSWORD_HASH = "{erased}";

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

    /**
     * docs/14 §14.1. An unverified account may also ask: somebody who registered, never clicked the
     * link and wants to be gone must be able to leave, or the record is permanent because of an email
     * they never opened.
     *
     * <p>A blocked account still cannot — it has to be unblocked first, which does trap somebody
     * blocked in error and is recorded as open question 20. An account already on its way out does not
     * get its thirty days restarted by asking twice.
     */
    public void requestDeletion(Instant now) {
        if (status != AccountStatus.ACTIVE && status != AccountStatus.PENDING_VERIFICATION) {
            throw new IllegalStateException(
                    "Only an active or unverified account can request deletion, but this one is "
                            + status);
        }
        status = AccountStatus.DELETION_REQUESTED;
        deletionRequestedAt = now;
        touch(now);
    }

    /**
     * Undoes a request inside the grace period (docs/14 §14.1).
     *
     * <p>It returns the account to the state it left rather than always to {@code ACTIVE}: somebody
     * who never confirmed their address and then changed their mind about leaving is unverified
     * again, not silently promoted.
     */
    public void cancelDeletion(Instant now) {
        if (status != AccountStatus.DELETION_REQUESTED) {
            throw new IllegalStateException(
                    "Only an account awaiting deletion can cancel it, but this one is " + status);
        }
        status = emailVerified ? AccountStatus.ACTIVE : AccountStatus.PENDING_VERIFICATION;
        deletionRequestedAt = null;
        touch(now);
    }

    /**
     * The end of the road. docs/14 §14.1 gives {@code DELETED} no transitions out of it, so this is
     * the one state change that cannot be undone.
     *
     * <p>The row survives — the administrative log and other modules' anonymised references point at
     * its id — but it stops carrying personal data. The address is overwritten and thereby
     * <em>released</em>: keeping it would store personal data past deletion and lock the person out of
     * the product for ever. Registering again with the same address creates a new account, with a new
     * id, connected to none of the old data.
     */
    public void markDeleted(Instant now) {
        if (status != AccountStatus.DELETION_REQUESTED) {
            throw new IllegalStateException(
                    "Only an account awaiting deletion can be deleted, but this one is " + status);
        }
        status = AccountStatus.DELETED;
        email = "deleted-" + id + DELETED_EMAIL_DOMAIN;
        passwordHash = ERASED_PASSWORD_HASH;
        blockedReason = null;
        deletionRequestedAt = null;
        touch(now);
    }

    /** True once the grace period of docs/03 §3.2 has run out for this account. */
    public boolean isDeletableAt(Instant cutoff) {
        return status == AccountStatus.DELETION_REQUESTED
                && deletionRequestedAt != null
                && !deletionRequestedAt.isAfter(cutoff);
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
