package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.internal.service.PersonalExerciseDisposal.OwnData;
import com.fitness.exercise.spi.ExerciseUsagePort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * docs/21 §21.1 for the catalogue: the person's own data goes, their unused exercises go, and the
 * exercises other people depend on stay behind marked instead of being deleted.
 */
class ErasedAuthorCleanupTest {

    private static final Instant NOW = Instant.parse("2026-08-17T10:00:00Z");
    private static final MuscleGroup CHEST = new MuscleGroup(
            UUID.fromString("10000000-0000-7000-8000-000000000001"), "CHEST", "Chest", "TORSO", 10);

    private static Exercise personal(UUID id, UUID owner) {
        return Exercise.personal(id, owner, "en", new ExerciseName("Personal press"),
                CHEST, MeasurementType.WEIGHT_REPS, NOW);
    }

    @Test
    void removesOwnDataAndSettlesEachOwnedExercise() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        PersonalExerciseDisposal disposal = mock(PersonalExerciseDisposal.class);
        UUID userId = UUID.randomUUID();
        UUID unused = UUID.randomUUID();
        UUID inUse = UUID.randomUUID();
        when(disposal.removeOwnData(userId)).thenReturn(new OwnData(4, 1));
        when(exercises.findCustomIdsOwnedBy(userId)).thenReturn(List.of(unused, inUse));
        when(disposal.deleteIfUnused(unused)).thenReturn(true);
        when(disposal.deleteIfUnused(inUse)).thenReturn(false);

        ErasedAuthorCleanup.Outcome outcome =
                new ErasedAuthorCleanup(exercises, disposal).cleanUp(userId);

        assertThat(outcome).isEqualTo(new ErasedAuthorCleanup.Outcome(4, 1, 1, 1));
        verify(disposal).markKept(inUse);
        verify(disposal, never()).markKept(unused);
    }

    /**
     * Own data has to be committed as gone before any exercise delete is attempted: a favourite and a
     * proposal both key into the catalogue without a cascade.
     */
    @Test
    void removesOwnDataBeforeTouchingExercises() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        PersonalExerciseDisposal disposal = mock(PersonalExerciseDisposal.class);
        UUID userId = UUID.randomUUID();
        when(disposal.removeOwnData(userId)).thenReturn(new OwnData(0, 0));
        when(exercises.findCustomIdsOwnedBy(userId)).thenReturn(List.of());

        new ErasedAuthorCleanup(exercises, disposal).cleanUp(userId);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(exercises, disposal);
        order.verify(disposal).removeOwnData(userId);
        order.verify(exercises).findCustomIdsOwnedBy(userId);
    }

    /**
     * Use in a <em>programme</em> is invisible from this module, so it arrives as a refused delete.
     * That must be read as "in use" and must not escape — an exception here would abandon the rest of
     * the person's exercises half-deleted.
     */
    @Test
    void aRefusedDeleteIsReadAsStillInUse() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        PersonalExerciseDisposal disposal = mock(PersonalExerciseDisposal.class);
        UUID userId = UUID.randomUUID();
        UUID inProgramme = UUID.randomUUID();
        UUID unused = UUID.randomUUID();
        when(disposal.removeOwnData(userId)).thenReturn(new OwnData(0, 0));
        when(exercises.findCustomIdsOwnedBy(userId)).thenReturn(List.of(inProgramme, unused));
        when(disposal.deleteIfUnused(inProgramme))
                .thenThrow(new DataIntegrityViolationException("in a programme"));
        when(disposal.deleteIfUnused(unused)).thenReturn(true);

        ErasedAuthorCleanup.Outcome outcome =
                new ErasedAuthorCleanup(exercises, disposal).cleanUp(userId);

        assertThat(outcome.kept()).isEqualTo(1);
        assertThat(outcome.deleted()).as("the rest are still processed").isEqualTo(1);
        verify(disposal).markKept(inProgramme);
    }

    @Test
    void disposal_deletesAnExerciseNothingRefersTo() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        UUID exerciseId = UUID.randomUUID();
        Exercise exercise = personal(exerciseId, UUID.randomUUID());
        when(exercises.findByIdForReference(exerciseId)).thenReturn(Optional.of(exercise));
        when(usage.isUsed(exerciseId)).thenReturn(false);
        when(exercises.hasInboundAlternativeReference(exerciseId)).thenReturn(false);

        assertThat(disposal(exercises, usage).deleteIfUnused(exerciseId)).isTrue();
        verify(exercises).delete(exercise);
    }

    /** Recorded in somebody's session: docs/04 §4.7 forbids deleting it. */
    @Test
    void disposal_refusesToDeleteAnExerciseUsedInARecordedSession() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        UUID exerciseId = UUID.randomUUID();
        Exercise exercise = personal(exerciseId, UUID.randomUUID());
        when(exercises.findByIdForReference(exerciseId)).thenReturn(Optional.of(exercise));
        when(usage.isUsed(exerciseId)).thenReturn(true);

        assertThat(disposal(exercises, usage).deleteIfUnused(exerciseId)).isFalse();
        verify(exercises, never()).delete(exercise);
    }

    @Test
    void disposal_refusesToDeleteAnExerciseSomebodyElseListsAsAnAlternative() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        UUID exerciseId = UUID.randomUUID();
        Exercise exercise = personal(exerciseId, UUID.randomUUID());
        when(exercises.findByIdForReference(exerciseId)).thenReturn(Optional.of(exercise));
        when(usage.isUsed(exerciseId)).thenReturn(false);
        when(exercises.hasInboundAlternativeReference(exerciseId)).thenReturn(true);

        assertThat(disposal(exercises, usage).deleteIfUnused(exerciseId)).isFalse();
        verify(exercises, never()).delete(exercise);
    }

    @Test
    void disposal_markKeptHidesTheExerciseAndIsIdempotent() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        UUID exerciseId = UUID.randomUUID();
        Exercise exercise = personal(exerciseId, UUID.randomUUID());
        when(exercises.findByIdForReference(exerciseId)).thenReturn(Optional.of(exercise));
        PersonalExerciseDisposal disposal = disposal(exercises, usage);

        disposal.markKept(exerciseId);
        Instant firstMark = exercise.getUpdatedAt();
        disposal.markKept(exerciseId);

        assertThat(exercise.isAuthorDeleted()).isTrue();
        assertThat(exercise.isHidden()).as("docs/04 §4.7: gone from search, readable where used").isTrue();
        assertThat(exercise.getUpdatedAt()).isEqualTo(firstMark);
    }

    @Test
    void disposal_removesFavouritesAndProposals() {
        ExerciseStore exercises = mock(ExerciseStore.class);
        ExerciseSubmissionStore submissions = mock(ExerciseSubmissionStore.class);
        UUID userId = UUID.randomUUID();
        when(exercises.deleteFavouritesOf(userId)).thenReturn(3);
        when(submissions.deleteAllOfAuthor(userId)).thenReturn(2);

        OwnData own = new PersonalExerciseDisposal(
                exercises, submissions, mock(ExerciseUsagePort.class),
                Clock.fixed(NOW, ZoneOffset.UTC)).removeOwnData(userId);

        assertThat(own).isEqualTo(new OwnData(3, 2));
    }

    private static PersonalExerciseDisposal disposal(ExerciseStore exercises, ExerciseUsagePort usage) {
        return new PersonalExerciseDisposal(
                exercises, mock(ExerciseSubmissionStore.class), usage, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
