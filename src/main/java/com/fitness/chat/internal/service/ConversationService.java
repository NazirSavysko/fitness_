package com.fitness.chat.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.internal.repository.UnreadCount;
import com.fitness.user.api.UserSummary;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The conversations a person is party to, and the unread counter behind all of them.
 *
 * <p>A conversation is never created from here. docs/21 §21.4 has {@code coaching} announce that a
 * collaboration began and this module react — there is no "start a conversation" action, because
 * there is nobody to start one with who is not already your trainer or your client.
 */
@Service
@RequiredArgsConstructor
public class ConversationService {

    private final ChatStore store;
    private final ChatAccess access;
    private final ChatDirectory directory;
    private final Clock clock;

    /**
     * docs/10 §10.2 and docs/21 §21.4: one conversation per pair, reused when the same two people
     * work together again. Called by the event listener, never by a person.
     */
    @Transactional
    public Conversation openFor(UUID trainerUserId, UUID clientUserId) {
        return store.findConversationBetween(trainerUserId, clientUserId)
                .orElseGet(() -> store.save(
                        Conversation.between(trainerUserId, clientUserId, clock.instant())));
    }

    @Transactional(readOnly = true)
    public List<ChatViews.Conversation> myConversations() {
        CurrentUser user = access.requireVerifiedUser();
        List<Conversation> mine = store.findConversationsInvolving(user.userId()).stream()
                .filter(conversation -> access.canRead(conversation, user.userId()))
                .toList();

        Set<UUID> counterparts = new LinkedHashSet<>();
        mine.forEach(conversation -> counterparts.add(conversation.counterpartOf(user.userId())));
        Map<UUID, UserSummary> names = directory.namesOf(counterparts);

        List<ChatViews.Conversation> views = new ArrayList<>(mine.size());
        for (Conversation conversation : mine) {
            boolean writable = access.isActiveTrainerOf(
                    conversation.getTrainerUserId(), conversation.getClientUserId());
            views.add(ChatMapper.toConversation(
                    conversation, user.userId(),
                    names.get(conversation.counterpartOf(user.userId())), writable));
        }
        return List.copyOf(views);
    }

    @Transactional(readOnly = true)
    public ChatViews.Conversation get(UUID conversationId) {
        CurrentUser user = access.requireVerifiedUser();
        Conversation conversation = access.requireReadable(
                store.findConversation(conversationId).orElseThrow(ChatErrors::conversationNotFound),
                user.userId());
        UUID counterpartId = conversation.counterpartOf(user.userId());
        return ChatMapper.toConversation(
                conversation, user.userId(),
                directory.namesOf(Set.of(counterpartId)).get(counterpartId),
                access.isActiveTrainerOf(
                        conversation.getTrainerUserId(), conversation.getClientUserId()));
    }

    /**
     * The endpoint every client polls every sixty seconds, whether or not a chat is open.
     *
     * <p>Two round trips, both bounded: one to {@code coaching} for the clients this person still
     * coaches, and one counting query for all their conversations at once. It stays O(1) statements
     * as the practice grows, which is the difference between a working application and a database
     * that melts at thirty clients.
     */
    @Transactional(readOnly = true)
    public List<ChatViews.Unread> unread() {
        CurrentUser user = access.requireVerifiedUser();
        List<UUID> liveClients = access.liveClientsOf(user.userId());
        List<UnreadCount> rows = store.unreadFor(user.userId(), liveClients);

        List<ChatViews.Unread> unread = new ArrayList<>(rows.size());
        for (UnreadCount row : rows) {
            unread.add(new ChatViews.Unread(
                    row.conversationId(), row.unreadCount(), row.newestMessageAt()));
        }
        return List.copyOf(unread);
    }

    /**
     * docs/21 §21.1: the person's messages go, the conversation and its marker stay. Called by the
     * account listener after the deletion window has passed.
     */
    @Transactional
    public void markParticipantDeleted(UUID userId, Instant now) {
        store.findConversationsInvolving(userId).forEach(conversation -> {
            conversation.markParticipantDeleted(userId, now);
            store.save(conversation);
        });
    }
}
