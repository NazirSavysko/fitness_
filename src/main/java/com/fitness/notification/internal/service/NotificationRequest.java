package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.NotificationType;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A listener's whole vocabulary: tell this person about this, with these values.
 *
 * <p>{@code subjectId} is what the notification is <em>about</em> — the comment, the relationship,
 * the file. It is the third part of the idempotency key of docs/12 §12.4, which is why it is
 * required and why it must never be a timestamp: the point of the key is that the same event
 * arriving twice produces the same notification.
 */
public record NotificationRequest(
        NotificationType type,
        UUID recipientUserId,
        String subjectId,
        Map<String, String> values,
        @Nullable String addressOverride
) {

    public NotificationRequest {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(recipientUserId, "recipientUserId");
        Objects.requireNonNull(subjectId, "subjectId");
        values = Map.copyOf(values);
    }

    public static Builder to(UUID recipientUserId, NotificationType type, UUID subjectId) {
        return new Builder(type, recipientUserId, subjectId.toString());
    }

    /**
     * For the two events whose subject is not a single identifier: the daily inactivity sweep, which
     * is one notification per client per day, and anything else that has to say "this occurrence"
     * rather than "this object".
     */
    public static Builder to(UUID recipientUserId, NotificationType type, String subjectId) {
        return new Builder(type, recipientUserId, subjectId);
    }

    /** docs/12 §12.4: {type}:{recipient}:{subject}, built from meaning and never from a clock. */
    public String idempotencyKey() {
        return type.name() + ":" + recipientUserId + ":" + subjectId;
    }

    public static final class Builder {

        private final NotificationType type;
        private final UUID recipientUserId;
        private final String subjectId;
        private final Map<String, String> values = new HashMap<>();
        private @Nullable String addressOverride;

        private Builder(NotificationType type, UUID recipientUserId, String subjectId) {
            this.type = type;
            this.recipientUserId = recipientUserId;
            this.subjectId = subjectId;
        }

        public Builder with(String key, @Nullable String value) {
            values.put(key, value == null ? "" : value);
            return this;
        }

        /**
         * Sends to this address rather than to the one on the account.
         *
         * <p>Exists for the verification email, which carries the address it is proving inside the
         * event. Everything else takes the address from {@code auth} at the moment of sending.
         */
        public Builder at(String address) {
            this.addressOverride = address;
            return this;
        }

        public NotificationRequest build() {
            return new NotificationRequest(type, recipientUserId, subjectId, values, addressOverride);
        }
    }
}
