package com.fitness.chat.internal.service;

import com.fitness.chat.internal.domain.ReferenceType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The read models of this module. No entity leaves the service layer. */
public final class ChatViews {

    private ChatViews() {
    }

    /**
     * A reference rendered as a card rather than a raw identifier (docs/10 §10.1). {@code label} is
     * what the client shows; the identifier is still there so it can be turned into a link.
     */
    public record Reference(
            ReferenceType type,
            UUID targetId,
            @Nullable String label,
            @Nullable LocalDate workoutDate
    ) {
    }

    /**
     * A deleted message keeps its place in the order and loses everything else: no body, no
     * attachments, no reference. The row has to stay so that cursors pointing at it still resolve
     * and so the other person sees that something was said and taken back (docs/10 §10.2).
     */
    public record Message(
            UUID id,
            UUID conversationId,
            UUID senderUserId,
            @Nullable String senderDisplayName,
            @Nullable UUID senderPhotoMediaId,
            @Nullable String body,
            @Nullable UUID replyToMessageId,
            @Nullable Reference reference,
            List<UUID> attachmentMediaIds,
            boolean deleted,
            Instant createdAt
    ) {

        public Message {
            attachmentMediaIds = List.copyOf(attachmentMediaIds);
        }
    }

    /**
     * A page of messages plus the cursor to carry into the next request. The cursor is a message
     * identifier and nothing else — opaque to the client, which only has to hand it back.
     */
    public record MessagePage(
            List<Message> messages,
            @Nullable UUID nextCursor,
            boolean hasMore
    ) {

        public MessagePage {
            messages = List.copyOf(messages);
        }
    }

    public record Conversation(
            UUID id,
            UUID counterpartUserId,
            @Nullable String counterpartDisplayName,
            @Nullable UUID counterpartPhotoMediaId,
            boolean counterpartDeleted,
            boolean writable,
            @Nullable Instant lastMessageAt,
            Instant createdAt
    ) {
    }

    /** Only conversations with something unread appear; a quiet trainer gets an empty list. */
    public record Unread(UUID conversationId, int unreadCount, @Nullable Instant newestMessageAt) {
    }

    public record Comment(
            UUID id,
            UUID targetId,
            UUID trainerUserId,
            @Nullable String trainerDisplayName,
            @Nullable String body,
            boolean deleted,
            Instant createdAt
    ) {
    }

    public record CommentCount(UUID workoutId, int comments) {
    }

    public record UploadTicket(UUID mediaFileId, String uploadUrl, Instant expiresAt) {
    }
}
