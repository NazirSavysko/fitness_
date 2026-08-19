package com.fitness.chat.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.ReferenceType;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.MediaPort;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.coaching.api.event.CoachingRelationEnded;
import com.fitness.coaching.api.event.CoachingRelationEstablished;
import com.fitness.user.api.UserFacade;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** docs/21 §21.1, §21.3 and §21.4: what this module does when something happens elsewhere. */
class ConversationLifecycleTest {

    private static final Instant NOW = Instant.parse("2026-08-16T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID CLIENT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    private final ChatStore store = mock(ChatStore.class);
    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final UserFacade users = mock(UserFacade.class);
    private final MediaPort media = mock(MediaPort.class);
    private final CommentService comments = mock(CommentService.class);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private ConversationService conversations;
    private CoachingRelationListener relations;
    private MessageErasureService erasure;

    @BeforeEach
    void setUp() {
        conversations = new ConversationService(
                store, new ChatAccess(currentUsers, coaching), new ChatDirectory(users), clock);
        relations = new CoachingRelationListener(conversations);
        erasure = new MessageErasureService(store, conversations, comments, media, clock);

        when(store.save(any(Conversation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(store.findConversationBetween(any(), any())).thenReturn(Optional.empty());
        when(store.findConversationsInvolving(any())).thenReturn(List.of());
        when(store.liveMessagesOf(any())).thenReturn(List.of());
    }

    @Test
    void aConversationIsCreatedWhenTheCollaborationBegins() {
        relations.on(new CoachingRelationEstablished(
                UUID.randomUUID(), UUID.randomUUID(), TRAINER, CLIENT, NOW));

        verify(store).save(any(Conversation.class));
    }

    /**
     * docs/10 §10.2: working with the same trainer again picks the conversation back up rather than
     * starting a second one, so the history of the first collaboration is still there.
     */
    @Test
    void aRepeatCollaborationContinuesTheSameConversation() {
        Conversation existing = Conversation.between(TRAINER, CLIENT, NOW.minusSeconds(86400));
        when(store.findConversationBetween(TRAINER, CLIENT)).thenReturn(Optional.of(existing));

        Conversation reused = conversations.openFor(TRAINER, CLIENT);

        assertThat(reused.getId()).isEqualTo(existing.getId());
        verify(store, never()).save(any(Conversation.class));
    }

    /**
     * The trainer's access disappears because {@code coaching} now answers differently, not because
     * anything here was removed. Ending a collaboration must never cost the client their history.
     */
    @Test
    void endingTheCollaborationDeletesNothing() {
        relations.on(new CoachingRelationEnded(
                UUID.randomUUID(), UUID.randomUUID(), TRAINER, CLIENT, TRAINER, NOW));

        verify(store, never()).save(any(Message.class));
        verify(store, never()).save(any(Conversation.class));
        verify(media, never()).delete(any(), any());
    }

    /**
     * docs/21 §21.1: the person's messages and attachments go, and the conversation says why the
     * other side is now looking at a column of tombstones.
     */
    @Test
    void deletingAnAccountErasesTheirMessagesAndLeavesTheMarker() {
        Conversation conversation = Conversation.between(TRAINER, CLIENT, NOW);
        UUID image = UUID.randomUUID();
        Message mine = Message.send(
                conversation, CLIENT, "Something I said", null,
                ReferenceType.NONE, null, List.of(image), NOW);
        when(store.liveMessagesOf(CLIENT)).thenReturn(List.of(mine));
        when(store.findConversationsInvolving(CLIENT)).thenReturn(List.of(conversation));

        int erased = erasure.erase(CLIENT);

        assertThat(erased).isEqualTo(1);
        assertThat(mine.isDeleted()).isTrue();
        assertThat(mine.getBody()).isNull();
        assertThat(mine.attachments()).isEmpty();
        assertThat(conversation.getClientDeletedAt()).isEqualTo(NOW);
        assertThat(conversation.getTrainerDeletedAt()).isNull();
        verify(media).delete(image, CLIENT);
        verify(comments).eraseCommentsBy(CLIENT);
    }

    /** The window of docs/21 §21.1 matters: erasing happens on deletion, not on the request. */
    @Test
    void theListenerReactsToTheDeletionRatherThanToTheRequest() {
        AccountLifecycleListener listener = new AccountLifecycleListener(erasure);

        listener.on(new AccountDeleted(UUID.randomUUID(), CLIENT, NOW));

        verify(store, times(1)).liveMessagesOf(CLIENT);
    }
}
