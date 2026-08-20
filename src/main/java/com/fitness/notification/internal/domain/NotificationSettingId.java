package com.fitness.notification.internal.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The key of {@link NotificationSetting}: one opinion per person per type. */
public class NotificationSettingId implements Serializable {

    private UUID userId;

    private NotificationType type;

    protected NotificationSettingId() {
    }

    public NotificationSettingId(UUID userId, NotificationType type) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = Objects.requireNonNull(type, "type");
    }

    public UUID userId() {
        return userId;
    }

    public NotificationType type() {
        return type;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof NotificationSettingId key
                && Objects.equals(userId, key.userId)
                && type == key.type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, type);
    }
}
