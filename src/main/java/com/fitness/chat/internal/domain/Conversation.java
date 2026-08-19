package com.fitness.chat.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One conversation per trainer–client pair, and only ever one.
 *
 * <p>docs/10 §10.2: a repeat collaboration with the same trainer continues the same conversation.
 * That is why the row survives the end of a relationship and why the unique index is on the pair
 * rather than on the relationship — a conversation outlives the thing that created it.
 *
 * <p>It holds no access rules. Whether the trainer may still read this is a question for
 * {@code coaching}, asked on every request; keeping a second copy of the answer here is how the two
 * end up disagreeing.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "conversation")
public class Conversation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "trainer_user_id", nullable = false, updatable = false)
    private UUID trainerUserId;

    @Column(name = "client_user_id", nullable = false, updatable = false)
    private UUID clientUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Kept on the row so the conversation list sorts without touching the message table. */
    @Nullable
    @Column(name = "last_message_at")
    private Instant lastMessageAt;

    /**
     * docs/21 §21.1: when somebody's account is deleted their messages go, but the conversation
     * stays and says so. Without the marker the other side is left with a wall of tombstones and no
     * explanation.
     */
    @Nullable
    @Column(name = "trainer_deleted_at")
    private Instant trainerDeletedAt;

    @Nullable
    @Column(name = "client_deleted_at")
    private Instant clientDeletedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Conversation() {
    }

    private Conversation(UUID id, UUID trainerUserId, UUID clientUserId, Instant now) {
        this.id = Objects.requireNonNull(id, "id");
        this.trainerUserId = Objects.requireNonNull(trainerUserId, "trainerUserId");
        this.clientUserId = Objects.requireNonNull(clientUserId, "clientUserId");
        if (trainerUserId.equals(clientUserId)) {
            throw new IllegalArgumentException("A conversation needs two different people");
        }
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    public static Conversation between(UUID trainerUserId, UUID clientUserId, Instant now) {
        return new Conversation(UUID.randomUUID(), trainerUserId, clientUserId, now);
    }

    public boolean involves(UUID userId) {
        return trainerUserId.equals(userId) || clientUserId.equals(userId);
    }

    public boolean isTrainer(UUID userId) {
        return trainerUserId.equals(userId);
    }

    /** The other person, for whoever is asking. */
    public UUID counterpartOf(UUID userId) {
        return isTrainer(userId) ? clientUserId : trainerUserId;
    }

    void recordMessageAt(Instant sentAt) {
        if (lastMessageAt == null || lastMessageAt.isBefore(sentAt)) {
            lastMessageAt = sentAt;
        }
    }

    /** Leaves the "user deleted" marker of docs/21 §21.1. The conversation itself is never removed. */
    public void markParticipantDeleted(UUID userId, Instant now) {
        if (trainerUserId.equals(userId) && trainerDeletedAt == null) {
            trainerDeletedAt = now;
        }
        if (clientUserId.equals(userId) && clientDeletedAt == null) {
            clientDeletedAt = now;
        }
    }

    public long version() {
        return version == null ? 0L : version;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof Conversation conversation && id != null && id.equals(conversation.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Conversation{id=" + id + "}";
    }
}
