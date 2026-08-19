package com.fitness.chat.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * An image on a message. Only the file identifier is kept, never a path or a link (docs/11 §11.4) —
 * links are issued fresh and short-lived every time somebody looks.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "message_attachment")
public class MessageAttachment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false, updatable = false)
    private Message message;

    @Column(name = "media_file_id", nullable = false, updatable = false)
    private UUID mediaFileId;

    /** Images keep the order the sender put them in. */
    @Column(name = "position", nullable = false)
    private int position;

    protected MessageAttachment() {
    }

    MessageAttachment(Message message, UUID mediaFileId, int position) {
        this.id = UUID.randomUUID();
        this.message = Objects.requireNonNull(message, "message");
        this.mediaFileId = Objects.requireNonNull(mediaFileId, "mediaFileId");
        this.position = position;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof MessageAttachment attachment && id != null && id.equals(attachment.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "MessageAttachment{mediaFileId=" + mediaFileId + "}";
    }
}
