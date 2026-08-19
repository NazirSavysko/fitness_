package com.fitness.chat.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * How far one participant has read in one conversation.
 *
 * <p>This row is what makes the unread endpoint survivable. Counting unread messages by scanning
 * for "everything since they last looked" means walking the message table on the most frequently
 * polled endpoint in the application; counting them from a stored pointer is an index range.
 *
 * <p>{@code lastReadCreatedAt} is the message's own timestamp, copied here on purpose. The pointer
 * the client sends is a message identifier, which is meaningless to an ordering — carrying its
 * position alongside it turns the count into a comparison against
 * {@code (created_at, id)}, the same total order the message cursor uses, with no join back to the
 * message table.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "message_read")
public class MessageRead {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "last_read_message_id", nullable = false)
    private UUID lastReadMessageId;

    @Column(name = "last_read_created_at", nullable = false)
    private Instant lastReadCreatedAt;

    @Column(name = "read_at", nullable = false)
    private Instant readAt;

    protected MessageRead() {
    }

    public MessageRead(UUID conversationId, UUID userId, Message message, Instant now) {
        this.id = UUID.randomUUID();
        this.conversationId = Objects.requireNonNull(conversationId, "conversationId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.lastReadMessageId = message.getId();
        this.lastReadCreatedAt = message.getCreatedAt();
        this.readAt = Objects.requireNonNull(now, "now");
    }

    /**
     * Moves the pointer forward, never back. Two devices polling the same conversation report
     * different positions constantly, and the older one must not undo the newer one's progress.
     */
    public void markRead(Message message, Instant now) {
        if (message.getCreatedAt().isBefore(lastReadCreatedAt)
                || (message.getCreatedAt().equals(lastReadCreatedAt)
                        && message.getId().compareTo(lastReadMessageId) <= 0)) {
            return;
        }
        this.lastReadMessageId = message.getId();
        this.lastReadCreatedAt = message.getCreatedAt();
        this.readAt = now;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof MessageRead read && id != null && id.equals(read.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "MessageRead{conversationId=" + conversationId + ", userId=" + userId + "}";
    }
}
