package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JpaExerciseFacadeTest {

    @Test
    void rawReferenceLookupNeedsNoAuthenticationAndIncludesHiddenSummary() {
        Instant now = Instant.parse("2026-08-14T10:00:00Z");
        UUID exerciseId = UUID.randomUUID();
        Exercise hidden = Exercise.common(
                exerciseId,
                null,
                "en",
                new ExerciseName("Bench press"),
                new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1),
                MeasurementType.WEIGHT_REPS,
                now
        );
        hidden.hide(now.plusSeconds(1));
        ExerciseStore store = mock(ExerciseStore.class);
        when(store.findByIdForReference(exerciseId)).thenReturn(Optional.of(hidden));
        when(store.findAllByIdsForReference(List.of(exerciseId))).thenReturn(List.of(hidden));
        JpaExerciseFacade facade = new JpaExerciseFacade(store, mock(ExerciseSubmissionStore.class));

        assertThat(facade.findById(exerciseId)).get().extracting(summary -> summary.hidden()).isEqualTo(true);
        assertThat(facade.findAllById(List.of(exerciseId))).containsKey(exerciseId);
    }

    @Test
    void usabilityDelegatesToScopedVisibleAndNotHiddenLookup() {
        UUID exerciseId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ExerciseStore store = mock(ExerciseStore.class);
        when(store.findUsableById(exerciseId, userId)).thenReturn(Optional.empty());

        assertThat(new JpaExerciseFacade(store, mock(ExerciseSubmissionStore.class))
                .isUsableBy(exerciseId, userId)).isFalse();
    }
}
