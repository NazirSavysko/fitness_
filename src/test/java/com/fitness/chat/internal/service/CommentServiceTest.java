package com.fitness.chat.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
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
import com.fitness.chat.api.event.WorkoutCommented;
import com.fitness.chat.internal.domain.WorkoutComment;
import com.fitness.chat.internal.repository.ChatStore;
import com.fitness.chat.spi.WorkoutSessionPort;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.configuration.properties.ChatProperties;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.api.UserFacade;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/** docs/10 §10.1 and docs/09 §9.4: comments are the trainer's, and the client keeps them. */
class CommentServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-16T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID CLIENT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID SESSION = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");

    private final ChatStore store = mock(ChatStore.class);
    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final UserFacade users = mock(UserFacade.class);
    private final WorkoutSessionPort workouts = mock(WorkoutSessionPort.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private CommentService comments;

    @BeforeEach
    void setUp() {
        comments = new CommentService(
                store,
                new ChatAccess(currentUsers, coaching),
                new ChatDirectory(users),
                workouts,
                new ChatProperties(4000, 2000, 5, 30, 50, 200),
                events,
                Clock.fixed(NOW, ZoneOffset.UTC));

        signedInAs(TRAINER);
        when(users.findUsers(any())).thenReturn(Map.of());
        when(workouts.ownerOfSession(SESSION)).thenReturn(Optional.of(CLIENT));
        when(store.save(any(WorkoutComment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(store.commentsOnSession(any())).thenReturn(List.of());
        when(store.commentCounts(anyCollection())).thenReturn(Map.of());
        collaborating(true, true);
    }

    @Test
    void anActiveTrainerMayComment() {
        ChatViews.Comment comment = comments.commentOnWorkout(SESSION, "Good depth on the squats");

        assertThat(comment.body()).isEqualTo("Good depth on the squats");
        assertThat(comment.trainerUserId()).isEqualTo(TRAINER);
        verify(events).publishEvent(any(WorkoutCommented.class));
    }

    @Test
    void aTrainerWithoutAnActiveRelationshipMayNot() {
        collaborating(false, false);

        assertThatThrownBy(() -> comments.commentOnWorkout(SESSION, "Still watching"))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.COMMENT_TRAINER_ONLY));
        verify(store, never()).save(any(WorkoutComment.class));
    }

    /** docs/07 §7.4: the client already has notes on their own session. Two features, one job. */
    @Test
    void theClientMayReadTheirSessionsCommentsButNotWriteOne() {
        signedInAs(CLIENT);

        assertThatCode(() -> comments.commentsOnWorkout(SESSION)).doesNotThrowAnyException();
        assertThatThrownBy(() -> comments.commentOnWorkout(SESSION, "Note to self"))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.COMMENT_TRAINER_ONLY));
    }

    /**
     * docs/09 §9.3 takes the trainer's access away when the collaboration ends. The comment is not
     * the trainer's to take with them — it was written for the client and stays with them.
     */
    @Test
    void commentsSurviveTheEndOfTheRelationshipAndStayVisibleToTheClient() {
        WorkoutComment existing = new WorkoutComment(SESSION, CLIENT, TRAINER, "Watch the elbow", NOW);
        when(store.commentsOnSession(SESSION)).thenReturn(List.of(existing));
        collaborating(false, false);

        signedInAs(CLIENT);
        List<ChatViews.Comment> visible = comments.commentsOnWorkout(SESSION);
        assertThat(visible).singleElement()
                .satisfies(comment -> assertThat(comment.body()).isEqualTo("Watch the elbow"));

        // And the trainer no longer reaches them.
        signedInAs(TRAINER);
        assertThatThrownBy(() -> comments.commentsOnWorkout(SESSION))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.COMMENT_NOT_FOUND));
    }

    /**
     * The endpoint prompt 49 could not build. Identifiers the caller has no business seeing are
     * dropped without a word: a per-identifier error is a way of testing which sessions exist.
     */
    @Test
    void theBulkCountsEndpointDropsWhatTheCallerMayNotSee() {
        UUID mine = UUID.randomUUID();
        UUID somebodyElses = UUID.randomUUID();
        when(workouts.ownersOfSessions(anyCollection()))
                .thenReturn(Map.of(mine, CLIENT, somebodyElses, STRANGER));
        when(store.commentCounts(anyCollection())).thenReturn(Map.of(mine, 3));

        List<ChatViews.CommentCount> counts = comments.commentCounts(List.of(mine, somebodyElses));

        assertThat(counts).containsExactly(new ChatViews.CommentCount(mine, 3));
    }

    /** A session with no comments still gets a row: the marker is "no", not "unknown". */
    @Test
    void aSessionWithNoCommentsIsAnsweredWithZero() {
        UUID mine = UUID.randomUUID();
        when(workouts.ownersOfSessions(anyCollection())).thenReturn(Map.of(mine, CLIENT));

        assertThat(comments.commentCounts(List.of(mine)))
                .containsExactly(new ChatViews.CommentCount(mine, 0));
    }

    @Test
    void theCountsEndpointAsksTheOwnersInOneCallAndCountsInOneQuery() {
        List<UUID> sessions = new ArrayList<>();
        Map<UUID, UUID> owners = new java.util.HashMap<>();
        for (int index = 0; index < 200; index++) {
            UUID sessionId = UUID.randomUUID();
            sessions.add(sessionId);
            owners.put(sessionId, CLIENT);
        }
        when(workouts.ownersOfSessions(anyCollection())).thenReturn(owners);

        assertThat(comments.commentCounts(sessions)).hasSize(200);

        verify(workouts, times(1)).ownersOfSessions(anyCollection());
        verify(store, times(1)).commentCounts(anyCollection());
    }

    @Test
    void moreThanTwoHundredIdentifiersIsRejected() {
        List<UUID> tooMany = new ArrayList<>();
        for (int index = 0; index < 201; index++) {
            tooMany.add(UUID.randomUUID());
        }

        assertThatThrownBy(() -> comments.commentCounts(tooMany))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(workouts, never()).ownersOfSessions(anyCollection());
    }

    @Test
    void anOverLongCommentIsRejected() {
        assertThatThrownBy(() -> comments.commentOnWorkout(SESSION, "x".repeat(2001)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    private void collaborating(boolean active, boolean live) {
        when(coaching.hasActiveRelation(TRAINER, CLIENT)).thenReturn(active);
        when(coaching.hasLiveRelation(TRAINER, CLIENT)).thenReturn(live);
    }

    private void signedInAs(UUID userId) {
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                userId, userId + "@example.test", true,
                Set.of(ApplicationRole.USER, ApplicationRole.TRAINER)));
    }
}
