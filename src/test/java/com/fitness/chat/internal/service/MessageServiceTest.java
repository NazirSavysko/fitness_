package com.fitness.chat.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.chat.api.event.MessageSent;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.ReferenceType;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.MediaPort;
import com.fitness.chat.spi.WorkoutSessionPort;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.configuration.properties.ChatProperties;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

/** docs/10 §10.2 and §10.4: what a message is, what it is not, and how much of it you may send. */
class MessageServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-16T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID CLIENT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private final ChatStore store = mock(ChatStore.class);
    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final UserFacade users = mock(UserFacade.class);
    private final WorkoutSessionPort workouts = mock(WorkoutSessionPort.class);
    private final ExerciseFacade exercises = mock(ExerciseFacade.class);
    private final MediaPort media = mock(MediaPort.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final ChatProperties limits = new ChatProperties(4000, 2000, 5, 30, 50, 200);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private MessageService messages;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        messages = new MessageService(
                store,
                new ChatAccess(currentUsers, coaching),
                new ChatDirectory(users),
                new ReferenceResolver(workouts, exercises),
                new SendRateLimiter(limits, clock),
                media, limits, events, clock);

        conversation = Conversation.between(TRAINER, CLIENT, NOW);
        signedInAs(CLIENT);
        when(coaching.hasActiveRelation(TRAINER, CLIENT)).thenReturn(true);
        when(coaching.hasLiveRelation(TRAINER, CLIENT)).thenReturn(true);
        when(store.findConversation(conversation.getId())).thenReturn(Optional.of(conversation));
        when(users.findUsers(any())).thenAnswer(invocation -> names(invocation.getArgument(0)));
        when(media.isUploaded(any(), any())).thenReturn(false);
    }

    @Test
    void aMessageGoesToAConversationAndAnnouncesItself() {
        ChatViews.Message sent = messages.send(command("Feeling strong today"));

        assertThat(sent.body()).isEqualTo("Feeling strong today");
        assertThat(sent.senderUserId()).isEqualTo(CLIENT);
        assertThat(sent.senderDisplayName()).isEqualTo("Person " + CLIENT);
        assertThat(sent.deleted()).isFalse();
        verify(events).publishEvent(any(MessageSent.class));
    }

    /**
     * There is no recipient to check, so "cannot send to a non-partner" is really "cannot reach a
     * conversation you are not in" — which is the same rule stated where it can be enforced.
     */
    @Test
    void somebodyOutsideTheConversationCannotSendIntoIt() {
        signedInAs(STRANGER);

        assertThatThrownBy(() -> messages.send(command("Hello")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(exception.code()).isEqualTo(ErrorCode.CONVERSATION_NOT_FOUND);
                });
        verify(store, never()).save(any(Message.class));
    }

    @Test
    void aDeletedMessageComesBackAsATombstoneWithNothingInIt() {
        Message message = Message.send(
                conversation, CLIENT, "Something I regret", null,
                ReferenceType.NONE, null, List.of(), NOW);
        when(store.findMessage(message.getId())).thenReturn(Optional.of(message));
        when(store.newestMessages(any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(message));

        messages.delete(message.getId());
        ChatViews.Message tombstone = messages.messages(conversation.getId(), null, null, null)
                .messages().getFirst();

        assertThat(tombstone.deleted()).isTrue();
        assertThat(tombstone.body()).isNull();
        assertThat(tombstone.attachmentMediaIds()).isEmpty();
        assertThat(tombstone.reference()).isNull();
        // The identity survives, which is what makes it a tombstone rather than a hole.
        assertThat(tombstone.id()).isEqualTo(message.getId());
        assertThat(tombstone.senderUserId()).isEqualTo(CLIENT);
        assertThat(tombstone.createdAt()).isEqualTo(NOW);
    }

    @Test
    void onlyTheSenderMayDeleteAMessage() {
        Message message = Message.send(
                conversation, CLIENT, "Mine", null, ReferenceType.NONE, null, List.of(), NOW);
        when(store.findMessage(message.getId())).thenReturn(Optional.of(message));
        signedInAs(TRAINER);

        assertThatThrownBy(() -> messages.delete(message.getId()))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.MESSAGE_NOT_YOURS));
    }

    @Test
    void anOverLongMessageIsRejected() {
        assertThatThrownBy(() -> messages.send(command("x".repeat(4001))))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void moreThanFiveImagesIsRejected() {
        List<UUID> six = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            six.add(UUID.randomUUID());
        }
        when(media.isUploaded(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> messages.send(command("Look", six)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    /**
     * A message pointing at a file that never landed would render as a broken frame in somebody
     * else's conversation, permanently, so it is refused rather than half delivered.
     */
    @Test
    void aMessageWithAnUnconfirmedAttachmentIsNotDelivered() {
        UUID image = UUID.randomUUID();
        when(media.isUploaded(image, CLIENT)).thenReturn(false);

        assertThatThrownBy(() -> messages.send(command("Look", List.of(image))))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.ATTACHMENT_NOT_CONFIRMED));
        verify(store, never()).save(any(Message.class));

        when(media.isUploaded(image, CLIENT)).thenReturn(true);
        assertThat(messages.send(command("Look", List.of(image))).attachmentMediaIds())
                .containsExactly(image);
    }

    /** docs/10 §10.4: thirty a minute, then 429 with a code the client can act on. */
    @Test
    void theRateLimitTriggersAndSaysSoMachineReadably() {
        for (int index = 0; index < 30; index++) {
            messages.send(command("Message " + index));
        }

        assertThatThrownBy(() -> messages.send(command("One too many")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(exception.code()).isEqualTo(ErrorCode.MESSAGE_RATE_LIMITED);
                });
    }

    /** A page of fifty messages from two people is one call into {@code user}, not fifty. */
    @Test
    void senderNamesArriveInOneBulkCallForTheWholePage() {
        List<Message> page = new ArrayList<>();
        for (int index = 0; index < 50; index++) {
            page.add(Message.send(
                    conversation, index % 2 == 0 ? CLIENT : TRAINER, "Message " + index,
                    null, ReferenceType.NONE, null, List.of(), NOW.plusSeconds(index)));
        }
        when(store.newestMessages(any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(page);

        ChatViews.MessagePage rendered = messages.messages(conversation.getId(), null, null, null);

        assertThat(rendered.messages()).hasSize(50);
        assertThat(rendered.messages().getFirst().senderDisplayName()).isNotNull();
        verify(users, times(1)).findUsers(any());
        verify(users, never()).requireUser(any());
    }

    /** A reference must point at something, and at something in this conversation. */
    @Test
    void aReferenceToSomebodyElsesSessionIsRefused() {
        UUID foreignSession = UUID.randomUUID();
        when(workouts.ownerOfSession(foreignSession)).thenReturn(Optional.of(STRANGER));

        assertThatThrownBy(() -> messages.send(new SendMessageCommand(
                conversation.getId(), "Look at this", null,
                ReferenceType.WORKOUT, foreignSession, List.of())))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.MESSAGE_REFERENCE_INVALID));
    }

    /** docs/10 §10.1: a reference renders as a card, not as an identifier. */
    @Test
    void aReferencedSessionRendersAsACard() {
        UUID sessionId = UUID.randomUUID();
        when(workouts.ownerOfSession(sessionId)).thenReturn(Optional.of(CLIENT));
        when(workouts.describeSession(sessionId)).thenReturn(Optional.of(
                new WorkoutSessionPort.SessionCard(
                        sessionId, CLIENT, "Push day", java.time.LocalDate.of(2026, 8, 14))));

        ChatViews.Message sent = messages.send(new SendMessageCommand(
                conversation.getId(), "About Friday", null,
                ReferenceType.WORKOUT, sessionId, List.of()));

        assertThat(sent.reference()).isNotNull();
        assertThat(sent.reference().type()).isEqualTo(ReferenceType.WORKOUT);
        assertThat(sent.reference().targetId()).isEqualTo(sessionId);
        assertThat(sent.reference().label()).isEqualTo("Push day");
        assertThat(sent.reference().workoutDate()).isEqualTo(java.time.LocalDate.of(2026, 8, 14));
    }

    private SendMessageCommand command(String body) {
        return command(body, List.of());
    }

    private SendMessageCommand command(String body, List<UUID> attachments) {
        return new SendMessageCommand(
                conversation.getId(), body, null, ReferenceType.NONE, null, attachments);
    }

    private void signedInAs(UUID userId) {
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                userId, userId + "@example.test", true, Set.of(ApplicationRole.USER)));
    }

    private static Map<UUID, UserSummary> names(Set<UUID> userIds) {
        Map<UUID, UserSummary> summaries = new LinkedHashMap<>();
        userIds.forEach(userId -> summaries.put(userId, new UserSummary(userId, "Person " + userId, null)));
        return summaries;
    }
}
