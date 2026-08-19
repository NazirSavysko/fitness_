package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    /** docs/10 §10.2: one conversation per pair, reused when the pair works together again. */
    Optional<Conversation> findByTrainerUserIdAndClientUserId(UUID trainerUserId, UUID clientUserId);

    @Query("""
            SELECT conversation
              FROM Conversation conversation
             WHERE conversation.trainerUserId = :userId OR conversation.clientUserId = :userId
             ORDER BY conversation.lastMessageAt DESC NULLS LAST, conversation.createdAt DESC
            """)
    List<Conversation> findAllInvolving(@Param("userId") UUID userId);
}
