package com.fitness.exercise.internal.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.video.VideoUrlResolver;
import com.fitness.exercise.spi.ExerciseMediaPort;
import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExerciseMutationSupportTest {

    @Test
    void updateAcceptsAbsentOrUnchangedMeasurementAndRejectsChangedValue() {
        Instant now = Instant.parse("2026-08-14T10:00:00Z");
        UUID owner = UUID.randomUUID();
        MuscleGroup muscle = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
        Equipment equipment = new Equipment(UUID.randomUUID(), "BENCH", "Bench", 1);
        Exercise exercise = Exercise.personal(
                UUID.randomUUID(), owner, "en", new ExerciseName("Bench press"), muscle,
                MeasurementType.WEIGHT_REPS, now);

        ExerciseStore store = mock(ExerciseStore.class);
        ExerciseReferenceService references = mock(ExerciseReferenceService.class);
        ExerciseMediaPort media = mock(ExerciseMediaPort.class);
        ExerciseUsagePort usage = mock(ExerciseUsagePort.class);
        VideoUrlResolver videos = mock(VideoUrlResolver.class);
        when(references.requireActiveMuscleGroup(muscle.getId())).thenReturn(muscle);
        when(references.requireActiveMuscleGroups(Set.of())).thenReturn(List.of());
        when(references.requireActiveEquipment(Set.of(equipment.getId()))).thenReturn(List.of(equipment));

        ExerciseMutationSupport support = new ExerciseMutationSupport(
                store, references, media, usage, videos, Clock.fixed(now, ZoneOffset.UTC));

        assertThatCode(() -> support.update(exercise, command(muscle, equipment, null), owner, false))
                .doesNotThrowAnyException();
        assertThatCode(() -> support.update(
                exercise, command(muscle, equipment, MeasurementType.WEIGHT_REPS), owner, false))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> support.update(
                exercise, command(muscle, equipment, MeasurementType.TIME), owner, false))
                .isInstanceOfSatisfying(BadRequestException.class, exception ->
                        org.assertj.core.api.Assertions.assertThat(exception.code())
                                .isEqualTo(ErrorCode.EXERCISE_MEASUREMENT_IMMUTABLE));
    }

    @Test
    void cardOwnershipIsBasedOnRequesterRatherThanPersonalKind() {
        Instant now = Instant.parse("2026-08-14T10:00:00Z");
        UUID owner = UUID.randomUUID();
        UUID administrator = UUID.randomUUID();
        MuscleGroup muscle = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
        Exercise personal = Exercise.personal(
                UUID.randomUUID(), owner, "en", new ExerciseName("Personal press"), muscle,
                MeasurementType.WEIGHT_REPS, now);
        Exercise common = Exercise.common(
                UUID.randomUUID(), null, "en", new ExerciseName("Common press"), muscle,
                MeasurementType.WEIGHT_REPS, now);
        ExerciseStore store = mock(ExerciseStore.class);
        when(store.findAllUsableByIds(List.of(), owner)).thenReturn(List.of());
        when(store.findAllUsableByIds(List.of(), administrator)).thenReturn(List.of());

        ExerciseMutationSupport support = new ExerciseMutationSupport(
                store,
                mock(ExerciseReferenceService.class),
                mock(ExerciseMediaPort.class),
                mock(ExerciseUsagePort.class),
                mock(VideoUrlResolver.class),
                Clock.fixed(now, ZoneOffset.UTC)
        );

        org.assertj.core.api.Assertions.assertThat(support.card(personal, owner, "en").ownedByCurrentUser())
                .isTrue();
        org.assertj.core.api.Assertions.assertThat(
                support.card(personal, administrator, "en").ownedByCurrentUser()).isFalse();
        org.assertj.core.api.Assertions.assertThat(support.card(common, owner, "en").ownedByCurrentUser())
                .isFalse();
    }

    @Test
    void hiddenAlternativeIsNotProjectedFromCard() {
        Instant now = Instant.parse("2026-08-14T10:00:00Z");
        UUID owner = UUID.randomUUID();
        MuscleGroup muscle = new MuscleGroup(UUID.randomUUID(), "CHEST", "Chest", null, 1);
        Exercise exercise = Exercise.personal(
                UUID.randomUUID(), owner, "en", new ExerciseName("Personal press"), muscle,
                MeasurementType.WEIGHT_REPS, now);
        Exercise alternative = Exercise.common(
                UUID.randomUUID(), null, "en", new ExerciseName("Hidden press"), muscle,
                MeasurementType.WEIGHT_REPS, now);
        exercise.replaceAlternatives(List.of(alternative), now);
        alternative.hide(now.plusSeconds(1));
        ExerciseStore store = mock(ExerciseStore.class);
        when(store.findAllUsableByIds(List.of(alternative.getId()), owner)).thenReturn(List.of());
        ExerciseMutationSupport support = new ExerciseMutationSupport(
                store,
                mock(ExerciseReferenceService.class),
                mock(ExerciseMediaPort.class),
                mock(ExerciseUsagePort.class),
                mock(VideoUrlResolver.class),
                Clock.fixed(now, ZoneOffset.UTC)
        );

        org.assertj.core.api.Assertions.assertThat(support.card(exercise, owner, "en").alternatives())
                .isEmpty();
    }

    private static UpdateExerciseCommand command(
            MuscleGroup muscle,
            Equipment equipment,
            MeasurementType measurementType
    ) {
        return new UpdateExerciseCommand(
                "Bench press",
                null,
                null,
                muscle.getId(),
                Set.of(),
                Set.of(equipment.getId()),
                measurementType,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of()
        );
    }
}
