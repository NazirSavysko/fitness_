package com.fitness.admin.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One line of the journal of docs/13 §13.3: who, what, when, on what, why, from where.
 *
 * <p><strong>Write once.</strong> There is no setter and no mutator, and the database rejects an
 * {@code UPDATE} or a {@code DELETE} on the table with a trigger — a log an administrator can edit
 * is not a log. That is also why it is never removed with an account: what it holds is an
 * identifier, and once the account behind it is erased that identifier resolves to nobody, which is
 * exactly the anonymised reference docs/21 §21.1 asks to keep.
 */
@Entity
@Table(schema = "admin_data", name = "admin_action_log")
public class AdminActionLog {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "admin_user_id", nullable = false, updatable = false)
    private UUID adminUserId;

    @Column(name = "action", nullable = false, updatable = false, length = 120)
    private String action;

    @Column(name = "target_type", nullable = false, updatable = false, length = 48)
    private String targetType;

    @Nullable
    @Column(name = "target_id", updatable = false)
    private UUID targetId;

    @Nullable
    @Column(name = "reason", updatable = false, length = 1000)
    private String reason;

    @Nullable
    @Column(name = "ip_address", updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminActionLog() {
    }

    public AdminActionLog(
            UUID id,
            UUID adminUserId,
            String action,
            String targetType,
            @Nullable UUID targetId,
            @Nullable String reason,
            @Nullable String ipAddress,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.adminUserId = Objects.requireNonNull(adminUserId, "adminUserId");
        this.action = requireText(action, "action");
        this.targetType = requireText(targetType, "targetType");
        this.targetId = targetId;
        this.reason = reason == null || reason.isBlank() ? null : truncate(reason.strip(), 1000);
        this.ipAddress = ipAddress == null || ipAddress.isBlank() ? null : truncate(ipAddress, 45);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID id() {
        return id;
    }

    public UUID adminUserId() {
        return adminUserId;
    }

    public String action() {
        return action;
    }

    public String targetType() {
        return targetType;
    }

    public @Nullable UUID targetId() {
        return targetId;
    }

    public @Nullable String reason() {
        return reason;
    }

    public @Nullable String ipAddress() {
        return ipAddress;
    }

    public Instant createdAt() {
        return createdAt;
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return truncate(value, 120);
    }

    private static String truncate(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit);
    }
}
