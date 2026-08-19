package com.fitness.chat.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * docs/10 §10.2 and docs/09 §9.5. Three states, and the asymmetry of the third is the point of the
 * feature rather than an oversight.
 */
class ChatAccessTest {

    private static final Instant NOW = Instant.parse("2026-08-16T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID CLIENT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);

    private ChatAccess access;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        access = new ChatAccess(currentUsers, coaching);
        conversation = Conversation.between(TRAINER, CLIENT, NOW);
        when(coaching.hasActiveRelation(any(), any())).thenReturn(false);
        when(coaching.hasLiveRelation(any(), any())).thenReturn(false);
    }

    @Test
    void whileTheCollaborationIsActiveBothReadAndWrite() {
        collaborating(true, true);

        assertThatCode(() -> access.requireReadable(conversation, TRAINER)).doesNotThrowAnyException();
        assertThatCode(() -> access.requireReadable(conversation, CLIENT)).doesNotThrowAnyException();
        assertThatCode(() -> access.requireWritable(conversation, TRAINER)).doesNotThrowAnyException();
        assertThatCode(() -> access.requireWritable(conversation, CLIENT)).doesNotThrowAnyException();
    }

    /**
     * docs/09 §9.5: a block freezes the collaboration rather than ending it, so the conversation is
     * still there and neither side can add to it.
     */
    @Test
    void aSuspendedCollaborationIsReadOnlyForBoth() {
        collaborating(false, true);

        assertThatCode(() -> access.requireReadable(conversation, TRAINER)).doesNotThrowAnyException();
        assertThatCode(() -> access.requireReadable(conversation, CLIENT)).doesNotThrowAnyException();

        assertReadOnly(() -> access.requireWritable(conversation, TRAINER));
        assertReadOnly(() -> access.requireWritable(conversation, CLIENT));
    }

    /**
     * The asymmetry of docs/10 §10.2: the client keeps the advice they were given, the trainer loses
     * a person who is no longer their client. Reported as missing rather than forbidden.
     */
    @Test
    void afterTerminationTheTrainerGets404AndTheClientStillReadsEverything() {
        collaborating(true, true);
        assertThatCode(() -> access.requireReadable(conversation, TRAINER)).doesNotThrowAnyException();

        collaborating(false, false);

        assertNotFound(() -> access.requireReadable(conversation, TRAINER));
        assertThat(access.canRead(conversation, TRAINER)).isFalse();

        assertThatCode(() -> access.requireReadable(conversation, CLIENT)).doesNotThrowAnyException();
        assertThat(access.canRead(conversation, CLIENT)).isTrue();
    }

    /** The client cannot write into a conversation whose collaboration is over either. */
    @Test
    void afterTerminationTheClientReadsButNoLongerWrites() {
        collaborating(false, false);

        assertReadOnly(() -> access.requireWritable(conversation, CLIENT));
    }

    /**
     * A stranger is told the conversation does not exist. A 403 would confirm that this pair are
     * talking to each other, which is exactly the directory docs/31 item 37 says must not exist.
     */
    @Test
    void aThirdPartyIsToldSomebodyElsesConversationDoesNotExist() {
        collaborating(true, true);

        assertNotFound(() -> access.requireReadable(conversation, STRANGER));
        assertNotFound(() -> access.requireWritable(conversation, STRANGER));
        assertThat(access.canRead(conversation, STRANGER)).isFalse();
    }

    private void collaborating(boolean active, boolean live) {
        when(coaching.hasActiveRelation(TRAINER, CLIENT)).thenReturn(active);
        when(coaching.hasLiveRelation(TRAINER, CLIENT)).thenReturn(live);
    }

    private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, exception -> {
            assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(exception.code()).isEqualTo(ErrorCode.CONVERSATION_NOT_FOUND);
        });
    }

    private static void assertReadOnly(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.code()).isEqualTo(ErrorCode.CONVERSATION_READ_ONLY));
    }
}
