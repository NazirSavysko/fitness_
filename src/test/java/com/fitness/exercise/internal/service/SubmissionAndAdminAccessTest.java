package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.api.event.ExerciseSubmissionCreated;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.domain.SubmissionStatus;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ForbiddenException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class SubmissionAndAdminAccessTest {

    private static final Instant NOW = Instant.parse("2026-08-14T10:00:00Z");

    @Test
    void submissionRequiresVerifiedOwnerAndPublishesOnlyForFirstPendingSubmission() {
        CurrentUserProvider users = mock(CurrentUserProvider.class);
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseSubmissionStore submissions = mock(ExerciseSubmissionStore.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        SubmissionService service = new SubmissionService(
                users, exercises, submissions, Clock.fixed(NOW, ZoneOffset.UTC), events);
        UUID exerciseId = UUID.randomUUID();

        when(users.requireCurrentUser()).thenReturn(user(ApplicationRole.USER, false));
        assertThatThrownBy(() -> service.submit(exerciseId)).isInstanceOf(ForbiddenException.class);

        CurrentUser owner = user(ApplicationRole.USER, true);
        Exercise personal = personal(exerciseId, owner.userId());
        when(users.requireCurrentUser()).thenReturn(owner);
        when(exercises.findOwnedById(exerciseId, owner.userId())).thenReturn(Optional.of(personal));
        when(submissions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SubmissionView created = service.submit(exerciseId);
        assertThat(created.status()).isEqualTo(SubmissionStatus.PENDING);
        verify(events).publishEvent(any(ExerciseSubmissionCreated.class));

        when(submissions.hasPending(exerciseId)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(exerciseId)).isInstanceOf(ConflictException.class);
    }

    @Test
    void adminServiceRequiresBothVerifiedEmailAndAdminRole() {
        CurrentUserProvider users = mock(CurrentUserProvider.class);
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseSubmissionStore submissions = mock(ExerciseSubmissionStore.class);
        ExerciseAdminService service = adminService(users, exercises, submissions);

        when(users.requireCurrentUser()).thenReturn(user(ApplicationRole.USER, true));
        assertThatThrownBy(() -> service.getCommonCard(UUID.randomUUID(), "en"))
                .isInstanceOf(ForbiddenException.class);

        when(users.requireCurrentUser()).thenReturn(user(ApplicationRole.ADMIN, false));
        assertThatThrownBy(() -> service.getCommonCard(UUID.randomUUID(), "en"))
                .isInstanceOf(ForbiddenException.class);
        verify(exercises, never()).findCommonById(any());
    }

    @Test
    void acceptedCommonExerciseIsProtectedBySubmissionReference() {
        CurrentUserProvider users = mock(CurrentUserProvider.class);
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseSubmissionStore submissions = mock(ExerciseSubmissionStore.class);
        ExerciseAdminService service = adminService(users, exercises, submissions);
        CurrentUser admin = user(ApplicationRole.ADMIN, true);
        Exercise common = common(UUID.randomUUID());
        when(users.requireCurrentUser()).thenReturn(admin);
        when(exercises.findCommonById(common.getId())).thenReturn(Optional.of(common));
        when(submissions.hasAny(common.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCommon(common.getId(), 0))
                .isInstanceOf(ConflictException.class);
        verify(exercises, never()).delete(any());
    }

    private static ExerciseAdminService adminService(
            CurrentUserProvider users,
            ExerciseStore exercises,
            ExerciseSubmissionStore submissions
    ) {
        return new ExerciseAdminService(
                users,
                exercises,
                submissions,
                mock(ExerciseMutationSupport.class),
                mock(ExerciseUsagePort.class),
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(ApplicationEventPublisher.class)
        );
    }

    private static CurrentUser user(ApplicationRole role, boolean verified) {
        return new CurrentUser(UUID.randomUUID(), "user@example.test", verified, Set.of(role));
    }

    private static Exercise personal(UUID id, UUID owner) {
        return Exercise.personal(id, owner, "en", new ExerciseName("Personal press"), muscle(),
                MeasurementType.WEIGHT_REPS, NOW);
    }

    private static Exercise common(UUID id) {
        return Exercise.common(id, null, "en", new ExerciseName("Common press"), muscle(),
                MeasurementType.WEIGHT_REPS, NOW);
    }

    private static MuscleGroup muscle() {
        return new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
    }
}
