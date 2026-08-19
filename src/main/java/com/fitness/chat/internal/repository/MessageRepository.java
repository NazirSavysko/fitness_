package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.Message;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MessageRepository extends JpaRepository<Message, UUID> {

    /**
     * Everything strictly after a point in the total order {@code (createdAt, id)}, oldest first.
     *
     * <p>Oldest first is not a preference. A page capped at fifty has to be resumable, and the only
     * order in which the caller can advance its cursor to the last row it saw and be certain nothing
     * fell between the pages is the one that walks forwards.
     */
    @Query("""
            SELECT message
              FROM Message message
             WHERE message.conversation.id = :conversationId
               AND (message.createdAt > :afterCreatedAt
                    OR (message.createdAt = :afterCreatedAt AND message.id > :afterId))
             ORDER BY message.createdAt ASC, message.id ASC
            """)
    List<Message> findAfter(
            @Param("conversationId") UUID conversationId,
            @Param("afterCreatedAt") Instant afterCreatedAt,
            @Param("afterId") UUID afterId,
            Pageable pageable);

    /** History, newest first, walking backwards from a cursor. */
    @Query("""
            SELECT message
              FROM Message message
             WHERE message.conversation.id = :conversationId
               AND (message.createdAt < :beforeCreatedAt
                    OR (message.createdAt = :beforeCreatedAt AND message.id < :beforeId))
             ORDER BY message.createdAt DESC, message.id DESC
            """)
    List<Message> findBefore(
            @Param("conversationId") UUID conversationId,
            @Param("beforeCreatedAt") Instant beforeCreatedAt,
            @Param("beforeId") UUID beforeId,
            Pageable pageable);

    /** The newest page, for a client opening a conversation with no cursor yet. */
    @Query("""
            SELECT message
              FROM Message message
             WHERE message.conversation.id = :conversationId
             ORDER BY message.createdAt DESC, message.id DESC
            """)
    List<Message> findNewest(@Param("conversationId") UUID conversationId, Pageable pageable);

    @Query("""
            SELECT message
              FROM Message message
             WHERE message.senderUserId = :userId AND message.deleted = FALSE
            """)
    List<Message> findLiveMessagesOf(@Param("userId") UUID userId);
}
