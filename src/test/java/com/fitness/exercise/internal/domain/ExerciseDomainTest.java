package com.fitness.exercise.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExerciseDomainTest {

    private static final Instant NOW = Instant.parse("2026-08-14T10:00:00Z");
    private static final MuscleGroup CHEST = new MuscleGroup(
            UUID.fromString("10000000-0000-7000-8000-000000000001"),
            "CHEST", "Chest", "TORSO", 10);

    @Test
    void normalizesExerciseNameAndRejectsControlCharacters() {
        assertThat(new ExerciseName("  Incline   press ").value()).isEqualTo("Incline press");
        assertThatIllegalArgumentException().isThrownBy(() -> new ExerciseName("Bad\nname"));
    }

    @Test
    void personalAndCommonOwnershipStatesAreExplicit() {
        UUID owner = UUID.randomUUID();
        Exercise personal = personal(UUID.randomUUID(), owner);
        Exercise common = common(UUID.randomUUID(), "Bench press");

        assertThat(personal.isCustom()).isTrue();
        assertThat(personal.getOwnerUserId()).isEqualTo(owner);
        assertThat(common.isCustom()).isFalse();
        assertThat(common.getOwnerUserId()).isNull();
    }

    @Test
    void usedExerciseRejectsMeasurementChange() {
        Exercise exercise = common(UUID.randomUUID(), "Bench press");

        assertThatIllegalStateException().isThrownBy(() -> exercise.reviseClassification(
                CHEST,
                MeasurementType.TIME,
                null,
                null,
                null,
                null,
                true,
                NOW.plusSeconds(1)
        ));
    }

    @Test
    void domainAllowsMeasurementChangeBeforeFirstUse() {
        Exercise exercise = common(UUID.randomUUID(), "Bench press");

        exercise.reviseClassification(
                CHEST, MeasurementType.TIME, null, null, null, null, false, NOW.plusSeconds(1));

        assertThat(exercise.getMeasurementType()).isEqualTo(MeasurementType.TIME);
    }

    @Test
    void alternativesCannotContainSelfOrDuplicates() {
        Exercise exercise = common(UUID.randomUUID(), "Bench press");
        Exercise alternative = common(UUID.randomUUID(), "Incline press");

        assertThatIllegalArgumentException().isThrownBy(() ->
                exercise.replaceAlternatives(List.of(exercise), NOW));
        assertThatIllegalArgumentException().isThrownBy(() ->
                exercise.replaceAlternatives(List.of(alternative, alternative), NOW));
    }

    @Test
    void hiddenLifecycleAndPhysicalDeleteGuardAreEnforced() {
        Exercise exercise = common(UUID.randomUUID(), "Bench press");
        exercise.hide(NOW.plusSeconds(1));
        assertThat(exercise.isHidden()).isTrue();
        assertThatIllegalStateException().isThrownBy(() -> exercise.hide(NOW.plusSeconds(2)));
        exercise.restore(NOW.plusSeconds(3));
        assertThat(exercise.isHidden()).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> exercise.requireDeletable(true));
    }

    @Test
    void translationFallsBackToBaseContent() {
        Exercise exercise = common(UUID.randomUUID(), "Bench press");
        exercise.upsertTranslation("uk", "Жим лежачи", null, null, NOW.plusSeconds(1));

        assertThat(ExerciseMapper.localizedName(exercise, "uk")).isEqualTo("Жим лежачи");
        assertThat(ExerciseMapper.localizedName(exercise, "de")).isEqualTo("Bench press");
    }

    @Test
    void definitionRulesRejectAllCrossFieldConflicts() {
        assertThatIllegalArgumentException().isThrownBy(() -> ExerciseDefinitionRules.validate(
                MeasurementType.REPS_ONLY, null, null, null, Set.of("BARBELL")));
        assertThatIllegalArgumentException().isThrownBy(() -> ExerciseDefinitionRules.validate(
                MeasurementType.DISTANCE_TIME, ExerciseCharacter.ISOLATION, null, null, Set.of("NONE")));
        assertThatIllegalArgumentException().isThrownBy(() -> ExerciseDefinitionRules.validate(
                MeasurementType.TIME, null, MovementType.CARDIO, Laterality.UNILATERAL, Set.of("NONE")));
    }

    private static Exercise personal(UUID id, UUID owner) {
        return Exercise.personal(id, owner, "en", new ExerciseName("Personal press"),
                CHEST, MeasurementType.WEIGHT_REPS, NOW);
    }

    private static Exercise common(UUID id, String name) {
        return Exercise.common(id, null, "en", new ExerciseName(name),
                CHEST, MeasurementType.WEIGHT_REPS, NOW);
    }
}
