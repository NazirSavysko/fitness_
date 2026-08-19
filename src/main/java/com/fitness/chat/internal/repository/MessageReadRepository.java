package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.MessageRead;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface MessageReadRepository extends JpaRepository<MessageRead, UUID> {

    Optional<MessageRead> findByConversationIdAndUserId(UUID conversationId, UUID userId);
}
