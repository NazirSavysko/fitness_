package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.spi.ExerciseUsageSource;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import com.fitness.shared.error.PreconditionFailedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

class ExerciseCatalogAccessTest {

    private static final Instant NOW = Instant.parse("2026-08-14T10:00:00Z");

    @Test
    void browseIsAllowedBeforeEmailVerificationButMutationIsDenied() {
        CurrentUser user = user(false);
        CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
        when(currentUsers.requireCurrentUser()).thenReturn(user);
        ExerciseStore store = mock(ExerciseStore.class);
        when(store.search(any(), any(), any())).thenReturn(Page.empty());
        ExerciseCatalogService service = service(currentUsers, store,
                mock(ExerciseSubmissionStore.class), mock(ExerciseUsage.class));
        ExerciseSearchQuery query = new ExerciseSearchQuery(
                null, null, Set.of(), null, null, false, false, "en");

        assertThatCode(() -> service.search(query, PageRequest.of(0, 20)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> service.createPersonal(mock(CreateExerciseCommand.class)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void ownershipFailureIsPrivateNotFoundAndStaleVersionIsPreconditionFailed() {
        CurrentUser user = user(true);
        CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
        when(currentUsers.requireCurrentUser()).thenReturn(user);
        ExerciseStore store = mock(ExerciseStore.class);
        ExerciseCatalogService service = service(currentUsers, store,
                mock(ExerciseSubmissionStore.class), mock(ExerciseUsage.class));
        UUID exerciseId = UUID.randomUUID();

        when(store.findOwnedById(exerciseId, user.userId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updatePersonal(
                exerciseId, mock(UpdateExerciseCommand.class), 0, "en"))
                .isInstanceOf(NotFoundException.class);

        Exercise owned = personal(exerciseId, user.userId());
        when(store.findOwnedById(exerciseId, user.userId())).thenReturn(Optional.of(owned));
        assertThatThrownBy(() -> service.updatePersonal(
                exerciseId, mock(UpdateExerciseCommand.class), 1, "en"))
                .isInstanceOf(PreconditionFailedException.class);
    }

    @Test
    void physicalDeleteIsBlockedByUsageOrSubmissionReference() {
        CurrentUser user = user(true);
        CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
        when(currentUsers.requireCurrentUser()).thenReturn(user);
        ExerciseStore store = mock(ExerciseStore.class);
        ExerciseSubmissionStore submissions = mock(ExerciseSubmissionStore.class);
        ExerciseUsage usage = mock(ExerciseUsage.class);
        ExerciseCatalogService service = service(currentUsers, store, submissions, usage);
        UUID exerciseId = UUID.randomUUID();
        Exercise owned = personal(exerciseId, user.userId());
        when(store.findOwnedById(exerciseId, user.userId())).thenReturn(Optional.of(owned));
        when(usage.sourcesUsing(exerciseId))
                .thenReturn(Set.of(ExerciseUsageSource.TRAINING_PROGRAMME));

        assertThatThrownBy(() -> service.deletePersonal(exerciseId, 0))
                .isInstanceOf(ConflictException.class);
        verify(store, never()).delete(any());

        when(usage.sourcesUsing(exerciseId)).thenReturn(Set.of());
        when(submissions.hasAny(exerciseId)).thenReturn(true);
        assertThatThrownBy(() -> service.deletePersonal(exerciseId, 0))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void favouriteCallsRemainSafeWhenRepeatedAndUnverifiedUserIsDenied() {
        UUID exerciseId = UUID.randomUUID();
        CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
        ExerciseStore store = mock(ExerciseStore.class);
        FavoriteService favorites = new FavoriteService(
                currentUsers, store, Clock.fixed(NOW, ZoneOffset.UTC));

        when(currentUsers.requireCurrentUser()).thenReturn(user(false));
        assertThatThrownBy(() -> favorites.add(exerciseId)).isInstanceOf(ForbiddenException.class);

        CurrentUser verified = user(true);
        Exercise exercise = personal(exerciseId, verified.userId());
        when(currentUsers.requireCurrentUser()).thenReturn(verified);
        when(store.findUsableById(exerciseId, verified.userId())).thenReturn(Optional.of(exercise));
        favorites.add(exerciseId);
        favorites.add(exerciseId);
        verify(store, times(2)).addFavourite(verified.userId(), exercise, NOW);
    }

    private static ExerciseCatalogService service(
            CurrentUserProvider currentUsers,
            ExerciseStore store,
            ExerciseSubmissionStore submissions,
            ExerciseUsage usage
    ) {
        return new ExerciseCatalogService(
                currentUsers,
                store,
                submissions,
                mock(ExerciseMutationSupport.class),
                usage,
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(ApplicationEventPublisher.class)
        );
    }

    private static CurrentUser user(boolean verified) {
        return new CurrentUser(UUID.randomUUID(), "user@example.test", verified, Set.of(ApplicationRole.USER));
    }

    private static Exercise personal(UUID id, UUID owner) {
        MuscleGroup group = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
        return Exercise.personal(id, owner, "en", new ExerciseName("Personal press"), group,
                MeasurementType.WEIGHT_REPS, NOW);
    }
}
