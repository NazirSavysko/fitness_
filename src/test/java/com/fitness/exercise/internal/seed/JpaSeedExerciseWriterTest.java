package com.fitness.exercise.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.spi.ExerciseUsagePort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class JpaSeedExerciseWriterTest {

    @Test
    void identicalSecondUpsertIsUnchangedAndDoesNotSaveAgain() {
        ExerciseStore store = mock(ExerciseStore.class);
        ExerciseReferenceService references = mock(ExerciseReferenceService.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        JpaSeedExerciseWriter writer = new JpaSeedExerciseWriter(store, references, usage, clock);
        MuscleGroup chest = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", "TORSO", 1);
        MuscleGroup triceps = new MuscleGroup(UUID.randomUUID(), "TRICEPS", "Triceps", "ARMS", 2);
        Equipment bodyweight = new Equipment(UUID.randomUUID(), "BODYWEIGHT", "Bodyweight", 1);
        SeedExerciseCommand command = SeedExerciseCommand.builder()
                .externalId("fixture-push-up")
                .name("Push Up")
                .description("Press away from the floor.")
                .primaryMuscleCode("CHEST")
                .secondaryMuscleCodes(List.of("TRICEPS"))
                .equipmentCodes(List.of("BODYWEIGHT"))
                .measurementType(MeasurementType.REPS_ONLY)
                .character(ExerciseCharacter.COMPOUND)
                .difficulty(Difficulty.BEGINNER)
                .imageMediaId(UUID.randomUUID())
                .build();

        when(references.requireActiveMuscleGroupByCode("CHEST")).thenReturn(chest);
        when(references.requireActiveMuscleGroupsByCodes(List.of("TRICEPS"))).thenReturn(List.of(triceps));
        when(references.requireActiveEquipmentByCodes(List.of("BODYWEIGHT"))).thenReturn(List.of(bodyweight));
        AtomicReference<Exercise> persisted = new AtomicReference<>();
        when(store.findByExternalId("fixture-push-up"))
                .thenAnswer(invocation -> Optional.ofNullable(persisted.get()));
        when(store.save(any(Exercise.class))).thenAnswer(invocation -> {
            Exercise exercise = invocation.getArgument(0);
            persisted.set(exercise);
            return exercise;
        });

        SeedWriteResult first = writer.upsert(command);
        SeedWriteResult second = writer.upsert(command);

        assertThat(first.outcome()).isEqualTo(SeedWriteResult.Outcome.CREATED);
        assertThat(second.outcome()).isEqualTo(SeedWriteResult.Outcome.UNCHANGED);
        assertThat(second.exerciseId()).isEqualTo(first.exerciseId());
        verify(store).save(any(Exercise.class));
        verify(usage, never()).isUsed(any(UUID.class));
    }
}
