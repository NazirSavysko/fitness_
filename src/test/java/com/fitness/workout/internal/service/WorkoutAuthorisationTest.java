package com.fitness.workout.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.spi.CoachingPort;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** docs/02 §2.3: a trainer reads a client's history and never writes to it. */
class WorkoutAuthorisationTest {

    private static final Instant NOW = Instant.parse("2026-01-02T18:00:00Z");
    private static final UUID CLIENT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final CoachingPort coaching = mock(CoachingPort.class);

    private WorkoutAccessRules access;
    private WorkoutSession session;

    @BeforeEach
    void setUp() {
        access = new WorkoutAccessRules(currentUsers, coaching);
        when(coaching.isActiveTrainerOf(any(), any())).thenReturn(false);
        when(coaching.hasActiveTrainer(any())).thenReturn(false);
        session = WorkoutSession.startFree(
                UUID.randomUUID(), CLIENT, "Day A", NOW, ZoneId.of("Europe/Kyiv"), NOW);
    }

    @Test
    void aTrainerWithAnActiveRelationshipReadsTheirClientsSession() {
        assertThat(access.canRead(session, TRAINER)).isFalse();

        when(coaching.isActiveTrainerOf(TRAINER, CLIENT)).thenReturn(true);

        assertThat(access.canRead(session, TRAINER)).isTrue();
        assertThatCode(() -> access.requireReadable(session, TRAINER)).doesNotThrowAnyException();
    }

    @Test
    void aTrainerNeverWritesToIt() {
        when(coaching.isActiveTrainerOf(TRAINER, CLIENT)).thenReturn(true);

        assertThatThrownBy(() -> access.requireWritable(session, TRAINER))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.WORKOUT_NOT_FOUND));
        assertThatCode(() -> access.requireWritable(session, CLIENT)).doesNotThrowAnyException();
    }

    @Test
    void accessDisappearsTheMomentTheRelationshipEnds() {
        when(coaching.isActiveTrainerOf(TRAINER, CLIENT)).thenReturn(true);
        assertThat(access.canRead(session, TRAINER)).isTrue();

        when(coaching.isActiveTrainerOf(TRAINER, CLIENT)).thenReturn(false);

        assertThat(access.canRead(session, TRAINER)).isFalse();
        assertThatThrownBy(() -> access.requireReadable(session, TRAINER))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.WORKOUT_NOT_FOUND));
    }

    @Test
    void aStrangerIsToldTheSessionDoesNotExistRatherThanThatTheyMayNotSeeIt() {
        assertThatThrownBy(() -> access.requireReadable(session, STRANGER))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.WORKOUT_NOT_FOUND));
    }

    @Test
    void withoutAnActiveTrainerThereIsNobodyToShowAVideoTo() {
        assertThatThrownBy(() -> access.requireActiveTrainerFor(CLIENT))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.WORKOUT_VIDEO_REQUIRES_TRAINER));

        when(coaching.hasActiveTrainer(CLIENT)).thenReturn(true);
        assertThatCode(() -> access.requireActiveTrainerFor(CLIENT)).doesNotThrowAnyException();
    }

    @Test
    void anUnverifiedEmailBlocksEverything() {
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                CLIENT, "client@example.test", false, Set.of(ApplicationRole.USER)));

        assertThatThrownBy(() -> access.requireVerifiedUser())
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
    }
}
