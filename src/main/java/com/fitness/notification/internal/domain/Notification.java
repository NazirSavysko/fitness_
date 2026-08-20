package com.fitness.notification.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One thing one person is to be told about, in their language, with everything the text needs.
 *
 * <p>Immutable once written. The payload is a snapshot taken when the event arrived rather than a
 * set of identifiers to look up later: docs/12 §12.4 requires a notification to render from itself,
 * and by the time an email actually leaves, the programme may have been renamed and the message
 * deleted.
 */
@Entity
@Table(schema = "notification_data", name = "notification")
public class Notification {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private UUID recipientUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 48)
    private NotificationType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, updatable = false)
    private String payload;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "language", nullable = false, updatable = false, length = 35)
    private String language;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(
            UUID id,
            UUID recipientUserId,
            NotificationType type,
            String payload,
            String idempotencyKey,
            String language,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.recipientUserId = Objects.requireNonNull(recipientUserId, "recipientUserId");
        this.type = Objects.requireNonNull(type, "type");
        this.payload = Objects.requireNonNull(payload, "payload");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        this.language = Objects.requireNonNull(language, "language");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID id() {
        return id;
    }

    public UUID recipientUserId() {
        return recipientUserId;
    }

    public NotificationType type() {
        return type;
    }

    public String payload() {
        return payload;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String language() {
        return language;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
