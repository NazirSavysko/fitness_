package com.fitness.chat.internal.service;

import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.ReferenceType;
import com.fitness.chat.internal.domain.VideoComment;
import com.fitness.chat.internal.domain.WorkoutComment;
import com.fitness.user.api.UserSummary;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Manual mapping from the aggregates to the read models. No entity leaves this class. */
final class ChatMapper {

    private ChatMapper() {
    }

    /**
     * A deleted message is built from four fields and nothing else. Not "the same record with the
     * body nulled out later" — the tombstone is constructed as a tombstone, so there is no path on
     * which a body or an attachment survives the deletion by accident.
     */
    static ChatViews.Message toMessage(
            Message message,
            Map<UUID, UserSummary> senders,
            Map<UUID, ChatViews.Reference> references) {
        UserSummary sender = senders.get(message.getSenderUserId());
        if (message.isDeleted()) {
            return new ChatViews.Message(
                    message.getId(),
                    message.getConversation().getId(),
                    message.getSenderUserId(),
                    sender == null ? null : sender.displayName(),
                    sender == null ? null : sender.photoMediaId(),
                    null, null, null, List.of(), true,
                    message.getCreatedAt());
        }
        return new ChatViews.Message(
                message.getId(),
                message.getConversation().getId(),
                message.getSenderUserId(),
                sender == null ? null : sender.displayName(),
                sender == null ? null : sender.photoMediaId(),
                message.getBody(),
                message.getReplyToMessageId(),
                reference(message, references),
                message.mediaFileIds(),
                false,
                message.getCreatedAt());
    }

    static ChatViews.Conversation toConversation(
            Conversation conversation, UUID viewerId, @Nullable UserSummary counterpart, boolean writable) {
        boolean counterpartDeleted = conversation.isTrainer(viewerId)
                ? conversation.getClientDeletedAt() != null
                : conversation.getTrainerDeletedAt() != null;
        return new ChatViews.Conversation(
                conversation.getId(),
                conversation.counterpartOf(viewerId),
                counterpart == null ? null : counterpart.displayName(),
                counterpart == null ? null : counterpart.photoMediaId(),
                counterpartDeleted,
                writable,
                conversation.getLastMessageAt(),
                conversation.getCreatedAt());
    }

    static ChatViews.Comment toComment(WorkoutComment comment, @Nullable UserSummary trainer) {
        return new ChatViews.Comment(
                comment.getId(), comment.getWorkoutSessionId(), comment.getTrainerUserId(),
                trainer == null ? null : trainer.displayName(),
                comment.getBody(), comment.isDeleted(), comment.getCreatedAt());
    }

    static ChatViews.Comment toComment(VideoComment comment, @Nullable UserSummary trainer) {
        return new ChatViews.Comment(
                comment.getId(), comment.getWorkoutVideoId(), comment.getTrainerUserId(),
                trainer == null ? null : trainer.displayName(),
                comment.getBody(), comment.isDeleted(), comment.getCreatedAt());
    }

    /**
     * Exhaustive over our own enum with no {@code default}: adding a fourth kind of reference must
     * not compile until somebody has said how it renders.
     */
    private static ChatViews.@Nullable Reference reference(
            Message message, Map<UUID, ChatViews.Reference> references) {
        UUID refId = message.getRefId();
        switch (message.getRefType()) {
            case NONE -> {
                return null;
            }
            case WORKOUT, EXERCISE -> {
                if (refId == null) {
                    return null;
                }
                return references.getOrDefault(
                        refId, new ChatViews.Reference(message.getRefType(), refId, null, null));
            }
        }
        throw new IllegalStateException("Unreachable: every reference type is handled above");
    }

    /** Collects the referenced targets of a page so they can be resolved together. */
    static Map<UUID, ReferenceType> referencedTargets(List<Message> messages) {
        Map<UUID, ReferenceType> targets = new java.util.LinkedHashMap<>();
        for (Message message : messages) {
            UUID refId = message.getRefId();
            if (!message.isDeleted() && refId != null && message.getRefType() != ReferenceType.NONE) {
                targets.put(refId, message.getRefType());
            }
        }
        return targets;
    }
}
