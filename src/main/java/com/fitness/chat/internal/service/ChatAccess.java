package com.fitness.chat.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who may read a conversation, and who may write in it.
 *
 * <p>Three states, and the asymmetry in the third is deliberate (docs/10 §10.2):
 *
 * <table>
 *   <caption>Access by relationship state</caption>
 *   <tr><td>active</td><td>both read and write</td></tr>
 *   <tr><td>suspended</td><td>both read, neither writes</td></tr>
 *   <tr><td>ended</td><td>the client reads everything; the trainer gets 404</td></tr>
 * </table>
 *
 * <p>The client keeps the history of advice they paid for; the trainer loses a person who is no
 * longer their client. docs/32 records this as revisitable.
 *
 * <p>Every answer comes from {@code coaching}. This module holds no copy of the relationship state,
 * because two copies is how a trainer ends up reading a conversation they were removed from.
 */
@Component
@RequiredArgsConstructor
class ChatAccess {

    private final CurrentUserProvider currentUsers;
    private final CoachingFacade coaching;

    CurrentUser requireVerifiedUser() {
        CurrentUser user = currentUsers.requireCurrentUser();
        if (!user.emailVerified()) {
            throw new ForbiddenException(
                    ErrorCode.EMAIL_NOT_VERIFIED, "A verified email address is required");
        }
        return user;
    }

    /** Throws 404 rather than 403, so a stranger cannot tell an existing pair from a made-up one. */
    Conversation requireReadable(Conversation conversation, UUID userId) {
        if (!canRead(conversation, userId)) {
            throw ChatErrors.conversationNotFound();
        }
        return conversation;
    }

    /**
     * Writing needs a live collaboration on top of readability. The order matters: a trainer whose
     * relationship ended is told the conversation does not exist, while a suspended pair — who can
     * still see it — is told plainly that it is frozen.
     */
    Conversation requireWritable(Conversation conversation, UUID userId) {
        requireReadable(conversation, userId);
        if (!coaching.hasActiveRelation(conversation.getTrainerUserId(), conversation.getClientUserId())) {
            throw ChatErrors.conversationReadOnly();
        }
        return conversation;
    }

    boolean canRead(Conversation conversation, UUID userId) {
        if (!conversation.involves(userId)) {
            return false;
        }
        // The client's own history never goes away; the trainer's does, the moment it ends.
        return !conversation.isTrainer(userId)
                || coaching.hasLiveRelation(
                        conversation.getTrainerUserId(), conversation.getClientUserId());
    }

    boolean isActiveTrainerOf(UUID trainerId, UUID clientId) {
        return coaching.hasActiveRelation(trainerId, clientId);
    }

    boolean hasLiveRelation(UUID trainerId, UUID clientId) {
        return coaching.hasLiveRelation(trainerId, clientId);
    }

    /** The clients this trainer still has, asked once per request instead of once per conversation. */
    java.util.List<UUID> liveClientsOf(UUID trainerId) {
        return coaching.liveClientsOf(trainerId);
    }
}
