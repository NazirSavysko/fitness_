package com.fitness.chat.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One message. Written once, never edited (docs/10 §10.2) — there is no setter for the body and no
 * endpoint that would call one.
 *
 * <p>Deleting is {@link #softDelete}: the row stays, the body and the attachments go, and what is
 * left is a tombstone saying somebody said something here and took it back. Removing the row
 * outright would silently renumber a conversation the other person may be reading right now, and
 * would let a cursor pointing at it fall off the end of the world.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "message")
public class Message {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @Column(name = "sender_user_id", nullable = false, updatable = false)
    private UUID senderUserId;

    @Nullable
    @Column(name = "body", length = ChatLimits.MAX_BODY_LENGTH)
    private String body;

    @Nullable
    @Column(name = "reply_to_message_id", updatable = false)
    private UUID replyToMessageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ref_type", nullable = false, length = 16)
    private ReferenceType refType;

    @Nullable
    @Column(name = "ref_id")
    private UUID refId;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "message", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<MessageAttachment> attachments = new ArrayList<>();

    protected Message() {
    }

    private Message(
            UUID id,
            Conversation conversation,
            UUID senderUserId,
            String body,
            @Nullable UUID replyToMessageId,
            ReferenceType refType,
            @Nullable UUID refId,
            Instant now
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.conversation = Objects.requireNonNull(conversation, "conversation");
        this.senderUserId = Objects.requireNonNull(senderUserId, "senderUserId");
        this.body = ChatLimits.requiredBody(body, ChatLimits.MAX_BODY_LENGTH);
        this.replyToMessageId = replyToMessageId;
        this.refType = Objects.requireNonNull(refType, "refType");
        this.refId = requireConsistentReference(refType, refId);
        this.createdAt = Objects.requireNonNull(now, "now");
        conversation.recordMessageAt(now);
    }

    public static Message send(
            Conversation conversation,
            UUID senderUserId,
            String body,
            @Nullable UUID replyToMessageId,
            ReferenceType refType,
            @Nullable UUID refId,
            List<UUID> mediaFileIds,
            Instant now
    ) {
        if (!conversation.involves(senderUserId)) {
            throw new IllegalArgumentException("Only a participant may write in a conversation");
        }
        Message message = new Message(
                UUID.randomUUID(), conversation, senderUserId, body,
                replyToMessageId, refType, refId, now);
        message.attach(mediaFileIds);
        return message;
    }

    /**
     * docs/10 §10.2: the message goes, the mark that it existed stays. The attachments are removed
     * here as well — a tombstone showing five images would defeat the point of deleting it.
     */
    public void softDelete() {
        deleted = true;
        body = null;
        refType = ReferenceType.NONE;
        refId = null;
        attachments.clear();
    }

    public boolean sentBy(UUID candidate) {
        return senderUserId.equals(candidate);
    }

    public List<MessageAttachment> attachments() {
        return Collections.unmodifiableList(attachments);
    }

    public List<UUID> mediaFileIds() {
        return attachments.stream().map(MessageAttachment::getMediaFileId).toList();
    }

    private void attach(List<UUID> mediaFileIds) {
        if (mediaFileIds.size() > ChatLimits.MAX_ATTACHMENTS) {
            throw new IllegalArgumentException(
                    "A message may carry at most " + ChatLimits.MAX_ATTACHMENTS + " images");
        }
        for (int position = 0; position < mediaFileIds.size(); position++) {
            attachments.add(new MessageAttachment(this, mediaFileIds.get(position), position));
        }
    }

    /**
     * A reference is a type and a target together or neither. Exhaustive on purpose and with no
     * {@code default}: a fourth kind of reference must not compile until somebody has decided what
     * it points at.
     */
    private static @Nullable UUID requireConsistentReference(
            ReferenceType refType, @Nullable UUID refId) {
        switch (refType) {
            case NONE -> {
                if (refId != null) {
                    throw new IllegalArgumentException("A message without a reference cannot have a target");
                }
                return null;
            }
            case WORKOUT, EXERCISE -> {
                if (refId == null) {
                    throw new IllegalArgumentException("A reference of type " + refType + " needs a target");
                }
                return refId;
            }
        }
        throw new IllegalStateException("Unreachable: every reference type is handled above");
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Message message && id != null && id.equals(message.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Message{id=" + id + ", deleted=" + deleted + "}";
    }
}
