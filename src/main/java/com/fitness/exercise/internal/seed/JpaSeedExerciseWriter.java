package com.fitness.exercise.internal.seed;

import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseDefinitionRules;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.internal.service.ExerciseUsage;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Not {@code final}: the {@code @Transactional} methods below need a proxy, and Boot proxies by
 * subclassing, which a final class makes impossible. A final class here stops the whole application
 * from starting.
 */
@Component
@RequiredArgsConstructor
class JpaSeedExerciseWriter implements SeedExerciseWriter {

    private final ExerciseStore store;
    private final ExerciseReferenceService references;
    private final ExerciseUsage usage;
    private final Clock clock;

    @Override
    @Transactional
    public SeedWriteResult upsert(SeedExerciseCommand command) {
        MuscleGroup primary = references.requireActiveMuscleGroupByCode(command.getPrimaryMuscleCode());
        List<MuscleGroup> secondary = references.requireActiveMuscleGroupsByCodes(
                command.getSecondaryMuscleCodes());
        List<Equipment> equipment = references.requireActiveEquipmentByCodes(command.getEquipmentCodes());
        requireConsistentDefinition(command, primary, secondary, equipment);

        return store.findByExternalId(command.getExternalId())
                .map(existing -> updateExisting(existing, command, primary, secondary, equipment))
                .orElseGet(() -> create(command, primary, secondary, equipment));
    }

    @Override
    @Transactional(readOnly = true)
    public long countImported() {
        return store.countImported();
    }

    private SeedWriteResult create(
            SeedExerciseCommand command,
            MuscleGroup primary,
            List<MuscleGroup> secondary,
            List<Equipment> equipment
    ) {
        Instant now = clock.instant();
        Exercise exercise = Exercise.common(
                UUID.randomUUID(),
                command.getExternalId(),
                "en",
                new ExerciseName(command.getName()),
                primary,
                command.getMeasurementType(),
                now);
        apply(exercise, command, primary, secondary, equipment, false, now);
        store.save(exercise);
        return new SeedWriteResult(exercise.getId(), SeedWriteResult.Outcome.CREATED);
    }

    private SeedWriteResult updateExisting(
            Exercise exercise,
            SeedExerciseCommand command,
            MuscleGroup primary,
            List<MuscleGroup> secondary,
            List<Equipment> equipment
    ) {
        if (exercise.isCustom() || exercise.getOwnerUserId() != null) {
            throw new IllegalStateException("A seed external id is already assigned to a personal exercise");
        }
        if (sameDefinition(exercise, command, primary, secondary, equipment)) {
            return new SeedWriteResult(exercise.getId(), SeedWriteResult.Outcome.UNCHANGED);
        }
        apply(exercise, command, primary, secondary, equipment, usage.isUsedAnywhere(exercise.getId()), clock.instant());
        store.save(exercise);
        return new SeedWriteResult(exercise.getId(), SeedWriteResult.Outcome.UPDATED);
    }

    private static void apply(
            Exercise exercise,
            SeedExerciseCommand command,
            MuscleGroup primary,
            List<MuscleGroup> secondary,
            List<Equipment> equipment,
            boolean alreadyUsed,
            Instant now
    ) {
        exercise.reviseContent(
                new ExerciseName(command.getName()),
                command.getDescription(),
                command.getCommonMistakes(),
                command.getImageMediaId(),
                now);
        exercise.reviseClassification(
                primary,
                command.getMeasurementType(),
                command.getMovementType(),
                command.getCharacter(),
                command.getDifficulty(),
                command.getLaterality(),
                alreadyUsed,
                now);
        exercise.replaceSecondaryMuscles(secondary, now);
        exercise.replaceEquipment(equipment, now);
    }

    private static void requireConsistentDefinition(
            SeedExerciseCommand command,
            MuscleGroup primary,
            Collection<MuscleGroup> secondary,
            Collection<Equipment> equipment
    ) {
        if (secondary.contains(primary)) {
            throw new IllegalArgumentException("The primary muscle group cannot also be secondary");
        }
        ExerciseDefinitionRules.validate(
                command.getMeasurementType(),
                command.getCharacter(),
                command.getMovementType(),
                command.getLaterality(),
                equipmentCodes(equipment));
    }

    private static boolean sameDefinition(
            Exercise exercise,
            SeedExerciseCommand command,
            MuscleGroup primary,
            Collection<MuscleGroup> secondary,
            Collection<Equipment> equipment
    ) {
        return "en".equalsIgnoreCase(exercise.getBaseLanguage())
                && exercise.getName().equals(new ExerciseName(command.getName()).value())
                && Objects.equals(exercise.getDescription(), command.getDescription())
                && Objects.equals(exercise.getCommonMistakes(), command.getCommonMistakes())
                && exercise.getPrimaryMuscle().equals(primary)
                && exercise.getMeasurementType() == command.getMeasurementType()
                && exercise.getMovementType() == command.getMovementType()
                && exercise.getCharacter() == command.getCharacter()
                && exercise.getDifficulty() == command.getDifficulty()
                && exercise.getLaterality() == command.getLaterality()
                && Objects.equals(exercise.getImageMediaId(), command.getImageMediaId())
                && muscleCodes(exercise.secondaryMuscles()).equals(muscleCodes(secondary))
                && equipmentCodes(exercise.equipment()).equals(equipmentCodes(equipment));
    }

    private static Set<String> muscleCodes(Collection<MuscleGroup> references) {
        return references.stream()
                .map(MuscleGroup::getCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<String> equipmentCodes(Collection<Equipment> references) {
        return references.stream()
                .map(Equipment::getCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
