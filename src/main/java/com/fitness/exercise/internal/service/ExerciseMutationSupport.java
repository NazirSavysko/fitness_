package com.fitness.exercise.internal.service;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseDefinitionRules;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.ExerciseVideoLink;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.video.VideoReference;
import com.fitness.exercise.internal.video.VideoUrlResolver;
import com.fitness.exercise.spi.ExerciseMediaPort;
import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
final class ExerciseMutationSupport {

    private final ExerciseStore store;
    private final ExerciseReferenceService references;
    private final ExerciseMediaPort media;
    private final ExerciseUsagePort usage;
    private final VideoUrlResolver videoResolver;
    private final Clock clock;

    Exercise createPersonal(UUID ownerUserId, CreateExerciseCommand command) {
        Instant now = clock.instant();
        MuscleGroup primary = references.requireActiveMuscleGroup(command.primaryMuscleGroupId());
        Exercise exercise = Exercise.personal(
                UUID.randomUUID(), ownerUserId, command.baseLanguage(),
                new ExerciseName(command.name()), primary, command.measurementType(), now);
        applyCreateDefinition(exercise, command, ownerUserId, false, now);
        return exercise;
    }

    Exercise createCommon(UUID administratorId, CreateExerciseCommand command) {
        Instant now = clock.instant();
        MuscleGroup primary = references.requireActiveMuscleGroup(command.primaryMuscleGroupId());
        Exercise exercise = Exercise.common(
                UUID.randomUUID(), null, command.baseLanguage(),
                new ExerciseName(command.name()), primary, command.measurementType(), now);
        applyCreateDefinition(exercise, command, administratorId, true, now);
        return exercise;
    }

    void update(
            Exercise exercise,
            UpdateExerciseCommand command,
            UUID actorUserId,
            boolean commonOnly
    ) {
        Instant now = clock.instant();
        MeasurementType effectiveMeasurement = command.measurementType() == null
                ? exercise.getMeasurementType()
                : command.measurementType();
        if (effectiveMeasurement != exercise.getMeasurementType()) {
            throw new BadRequestException(
                    ErrorCode.EXERCISE_MEASUREMENT_IMMUTABLE,
                    "Measurement type is immutable; omit it or send its current value"
            );
        }
        MuscleGroup primary = references.requireActiveMuscleGroup(command.primaryMuscleGroupId());
        List<MuscleGroup> secondary = references.requireActiveMuscleGroups(command.secondaryMuscleGroupIds());
        rejectPrimaryAsSecondary(primary, secondary);
        List<Equipment> equipment = references.requireActiveEquipment(command.equipmentIds());
        validateDefinition(effectiveMeasurement, command.character(), command.movementType(),
                command.laterality(), equipment);
        requireUsableImage(command.imageMediaId(), actorUserId);

        exercise.reviseContent(
                new ExerciseName(command.name()), command.description(), command.commonMistakes(),
                command.imageMediaId(), now);
        exercise.reviseClassification(
                primary, effectiveMeasurement, command.movementType(), command.character(),
                command.difficulty(), command.laterality(), usage.isUsed(exercise.getId()), now);
        exercise.replaceSecondaryMuscles(secondary, now);
        exercise.replaceEquipment(equipment, now);
        exercise.replaceVideos(resolveVideos(command.videos()), now);
        exercise.replaceAlternatives(resolveAlternatives(
                exercise.getId(), command.alternativeExerciseIds(), actorUserId, commonOnly), now);
    }

    ExerciseCardView card(Exercise exercise, UUID userId, String languageTag) {
        List<UUID> alternativeIds = exercise.alternatives().stream().map(Exercise::getId).toList();
        List<Exercise> visible = store.findAllUsableByIds(alternativeIds, userId);
        return ExerciseMapper.toCard(
                exercise,
                languageTag,
                store.isFavourite(userId, exercise.getId()),
                exercise.isCustom() && userId.equals(exercise.getOwnerUserId()),
                visible
        );
    }

    private void applyCreateDefinition(
            Exercise exercise,
            CreateExerciseCommand command,
            UUID actorUserId,
            boolean commonOnly,
            Instant now
    ) {
        List<MuscleGroup> secondary = references.requireActiveMuscleGroups(command.secondaryMuscleGroupIds());
        rejectPrimaryAsSecondary(exercise.getPrimaryMuscle(), secondary);
        List<Equipment> equipment = references.requireActiveEquipment(command.equipmentIds());
        validateDefinition(command.measurementType(), command.character(), command.movementType(),
                command.laterality(), equipment);
        requireUsableImage(command.imageMediaId(), actorUserId);

        exercise.reviseContent(
                new ExerciseName(command.name()), command.description(), command.commonMistakes(),
                command.imageMediaId(), now);
        exercise.reviseClassification(
                exercise.getPrimaryMuscle(), command.measurementType(), command.movementType(),
                command.character(), command.difficulty(), command.laterality(), false, now);
        exercise.replaceSecondaryMuscles(secondary, now);
        exercise.replaceEquipment(equipment, now);
        exercise.replaceVideos(resolveVideos(command.videos()), now);
        exercise.replaceAlternatives(resolveAlternatives(
                exercise.getId(), command.alternativeExerciseIds(), actorUserId, commonOnly), now);
    }

    private void requireUsableImage(@org.jspecify.annotations.Nullable UUID imageMediaId, UUID actorUserId) {
        if (imageMediaId != null && !media.isUsable(imageMediaId, actorUserId)) {
            throw new BadRequestException(ErrorCode.INVALID_EXERCISE_IMAGE,
                    "The image is not available for this exercise");
        }
    }

    private List<ExerciseVideoLink> resolveVideos(Collection<VideoCommand> commands) {
        List<VideoCommand> safeCommands = List.copyOf(Objects.requireNonNull(commands, "videos"));
        if (safeCommands.size() > 3) {
            throw invalid("An exercise may contain at most three video links");
        }
        var result = new java.util.ArrayList<ExerciseVideoLink>(safeCommands.size());
        for (int index = 0; index < safeCommands.size(); index++) {
            VideoCommand command = safeCommands.get(index);
            VideoReference parsed;
            try {
                VideoReference resolved = videoResolver.resolve(command.originalUrl());
                parsed = switch (resolved) {
                    case VideoReference(var provider, var key, var parsedStart) ->
                            new VideoReference(
                                    provider,
                                    key,
                                    command.startSeconds() == null ? parsedStart : command.startSeconds()
                            );
                };
            } catch (IllegalArgumentException exception) {
                throw invalid(exception.getMessage());
            }
            result.add(new ExerciseVideoLink(
                    UUID.randomUUID(), command.originalUrl(), parsed, command.title(), index));
        }
        return List.copyOf(result);
    }

    private List<Exercise> resolveAlternatives(
            UUID exerciseId,
            Collection<UUID> requestedIds,
            UUID actorUserId,
            boolean commonOnly
    ) {
        List<UUID> orderedIds = List.copyOf(Objects.requireNonNull(requestedIds, "alternativeExerciseIds"));
        if (orderedIds.size() > 5 || new LinkedHashSet<>(orderedIds).size() != orderedIds.size()) {
            throw invalid("Alternative exercises must be unique and contain at most five ids");
        }
        if (orderedIds.contains(exerciseId)) {
            throw invalid("An exercise cannot be its own alternative");
        }
        List<Exercise> found = commonOnly
                ? store.findAllUsableCommonByIds(orderedIds)
                : store.findAllUsableByIds(orderedIds, actorUserId);
        if (found.size() != orderedIds.size()) {
            throw new NotFoundException(ErrorCode.INVALID_EXERCISE_REFERENCE,
                    "One or more alternative exercises are unavailable");
        }
        Map<UUID, Exercise> byId = new LinkedHashMap<>();
        found.forEach(item -> byId.put(item.getId(), item));
        return orderedIds.stream().map(byId::get).toList();
    }

    private static void validateDefinition(
            MeasurementType measurementType,
            ExerciseCharacter character,
            com.fitness.exercise.internal.domain.MovementType movementType,
            com.fitness.exercise.internal.domain.Laterality laterality,
            Collection<Equipment> equipment
    ) {
        try {
            ExerciseDefinitionRules.validate(
                    measurementType, character, movementType, laterality,
                    equipment.stream().map(Equipment::getCode).collect(java.util.stream.Collectors.toSet()));
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
    }

    private static void rejectPrimaryAsSecondary(MuscleGroup primary, Collection<MuscleGroup> secondary) {
        if (secondary.contains(primary)) {
            throw invalid("The primary muscle group cannot also be secondary");
        }
    }

    private static BadRequestException invalid(String detail) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, detail);
    }
}
