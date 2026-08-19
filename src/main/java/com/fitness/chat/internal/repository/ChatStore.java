package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.MessageRead;
import com.fitness.chat.internal.domain.VideoComment;
import com.fitness.chat.internal.domain.WorkoutComment;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** The only way into the tables of this module. */
@Repository
@RequiredArgsConstructor
public class ChatStore {

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final MessageReadRepository reads;
    private final WorkoutCommentRepository workoutComments;
    private final VideoCommentRepository videoComments;
    private final UnreadQueries unread;

    public Optional<Conversation> findConversation(UUID conversationId) {
        return conversations.findById(conversationId);
    }

    public Optional<Conversation> findConversationBetween(UUID trainerUserId, UUID clientUserId) {
        return conversations.findByTrainerUserIdAndClientUserId(trainerUserId, clientUserId);
    }

    public List<Conversation> findConversationsInvolving(UUID userId) {
        return conversations.findAllInvolving(userId);
    }

    public Conversation save(Conversation conversation) {
        return conversations.save(conversation);
    }

    public Optional<Message> findMessage(UUID messageId) {
        return messages.findById(messageId);
    }

    public Message save(Message message) {
        return messages.save(message);
    }

    /** Oldest first, so a capped page can be resumed without a gap. See {@link MessageRepository}. */
    public List<Message> messagesAfter(UUID conversationId, Message cursor, int limit) {
        return messages.findAfter(
                conversationId, cursor.getCreatedAt(), cursor.getId(), PageRequest.of(0, limit));
    }

    public List<Message> messagesBefore(UUID conversationId, Message cursor, int limit) {
        return messages.findBefore(
                conversationId, cursor.getCreatedAt(), cursor.getId(), PageRequest.of(0, limit));
    }

    public List<Message> newestMessages(UUID conversationId, int limit) {
        return messages.findNewest(conversationId, PageRequest.of(0, limit));
    }

    public List<Message> liveMessagesOf(UUID userId) {
        return messages.findLiveMessagesOf(userId);
    }

    public Optional<MessageRead> findReadPointer(UUID conversationId, UUID userId) {
        return reads.findByConversationIdAndUserId(conversationId, userId);
    }

    public MessageRead save(MessageRead pointer) {
        return reads.save(pointer);
    }

    /** One statement, however many conversations the caller is party to. */
    public List<UnreadCount> unreadFor(UUID userId, Collection<UUID> liveClientIds) {
        return unread.unreadFor(userId, liveClientIds);
    }

    public List<WorkoutComment> commentsOnSession(UUID workoutSessionId) {
        return workoutComments.findByWorkoutSessionIdOrderByCreatedAtAsc(workoutSessionId);
    }

    public Optional<WorkoutComment> findWorkoutComment(UUID commentId) {
        return workoutComments.findById(commentId);
    }

    public WorkoutComment save(WorkoutComment comment) {
        return workoutComments.save(comment);
    }

    public List<WorkoutComment> workoutCommentsBy(UUID trainerUserId) {
        return workoutComments.findByTrainerUserIdAndDeletedFalse(trainerUserId);
    }

    /** One statement for the whole page of sessions; sessions with no comments are absent. */
    public Map<UUID, Integer> commentCounts(Collection<UUID> workoutIds) {
        if (workoutIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Integer> counts = new HashMap<>();
        for (Object[] row : workoutComments.countBySession(workoutIds)) {
            counts.put((UUID) row[0], ((Number) row[1]).intValue());
        }
        return Map.copyOf(counts);
    }

    public List<VideoComment> commentsOnVideo(UUID workoutVideoId) {
        return videoComments.findByWorkoutVideoIdOrderByCreatedAtAsc(workoutVideoId);
    }

    public VideoComment save(VideoComment comment) {
        return videoComments.save(comment);
    }

    public List<VideoComment> videoCommentsBy(UUID trainerUserId) {
        return videoComments.findByTrainerUserIdAndDeletedFalse(trainerUserId);
    }
}
