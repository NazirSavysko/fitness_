package com.fitness.notification.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One person's answer for one optional type (docs/12 §12.2).
 *
 * <p>A row exists only where somebody has said something. No row means the default, and the default
 * is on — docs/52 §9 is explicit that a settings row must not be a precondition for receiving
 * anything, because the alternative is silence for everybody who never opened the screen.
 */
@Entity
@IdClass(NotificationSettingId.class)
@Table(schema = "notification_data", name = "notification_settings")
public class NotificationSetting {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 48)
    private NotificationType type;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationSetting() {
    }

    public NotificationSetting(UUID userId, NotificationType type, boolean enabled, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = Objects.requireNonNull(type, "type");
        this.enabled = enabled;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void set(boolean enabled, Instant now) {
        this.enabled = enabled;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public UUID userId() {
        return userId;
    }

    public NotificationType type() {
        return type;
    }

    public boolean enabled() {
        return enabled;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
