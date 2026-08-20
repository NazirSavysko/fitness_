package com.fitness.notification.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * The two choices docs/12 §12.2 makes about a person rather than about a type: the single switch
 * that silences everything optional, and the daily digest instead of separate emails.
 *
 * <p>Kept out of the per-type table because they are not per-type. Repeating "digest" on fourteen
 * rows would be fourteen chances for it to disagree with itself, and answering "is this person in
 * digest mode?" would depend on which row you happened to read.
 */
@Entity
@Table(schema = "notification_data", name = "notification_preferences")
public class NotificationPreferences {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "optional_enabled", nullable = false)
    private boolean optionalEnabled;

    @Column(name = "digest_mode", nullable = false)
    private boolean digestMode;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreferences() {
    }

    public NotificationPreferences(UUID userId, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.optionalEnabled = true;
        this.digestMode = false;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void update(boolean optionalEnabled, boolean digestMode, Instant now) {
        this.optionalEnabled = optionalEnabled;
        this.digestMode = digestMode;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public UUID userId() {
        return userId;
    }

    public boolean optionalEnabled() {
        return optionalEnabled;
    }

    public boolean digestMode() {
        return digestMode;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
