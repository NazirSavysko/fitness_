package com.fitness.chat.internal.service;

import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.MediaPort;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erasing one person from every conversation they were in (docs/21 §21.1).
 *
 * <p>The messages become tombstones rather than disappearing. Removing the rows would leave the
 * other person with a conversation that reads as though they had been talking to themselves, and
 * would strand any cursor pointing into it. The conversation carries a marker saying the account is
 * gone, so what is left explains itself.
 *
 * <p>Their comments go the same way. A comment survives the end of a collaboration, but not the end
 * of the person — and the client's session history keeps its shape either way.
 */
@Service
@RequiredArgsConstructor
public class MessageErasureService {

    private final ChatStore store;
    private final ConversationService conversations;
    private final CommentService comments;
    private final MediaPort media;
    private final Clock clock;

    @Transactional
    public int erase(UUID userId) {
        List<Message> mine = store.liveMessagesOf(userId);
        for (Message message : mine) {
            List<UUID> attachments = message.mediaFileIds();
            message.softDelete();
            store.save(message);
            attachments.forEach(mediaFileId -> media.delete(mediaFileId, userId));
        }
        comments.eraseCommentsBy(userId);
        conversations.markParticipantDeleted(userId, clock.instant());
        return mine.size();
    }
}
