package com.fitness.exercise.web;

import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.internal.service.CreateExerciseCommand;
import com.fitness.exercise.internal.service.ExerciseCardView;
import com.fitness.exercise.internal.service.ExerciseSearchQuery;
import com.fitness.exercise.internal.service.ReferenceView;
import com.fitness.exercise.internal.service.SubmissionView;
import com.fitness.exercise.internal.service.TranslationCommand;
import com.fitness.exercise.internal.service.UpdateExerciseCommand;
import com.fitness.exercise.internal.service.VideoCommand;
import com.fitness.exercise.internal.service.VideoView;
import com.fitness.exercise.web.dto.AlternativeExerciseResponse;
import com.fitness.exercise.web.dto.EquipmentResponse;
import com.fitness.exercise.web.dto.ExerciseCard;
import com.fitness.exercise.web.dto.ExerciseListItem;
import com.fitness.exercise.web.dto.ExerciseMutationRequest;
import com.fitness.exercise.web.dto.ExerciseSearchRequest;
import com.fitness.exercise.web.dto.ExerciseSubmissionResponse;
import com.fitness.exercise.web.dto.MuscleGroupResponse;
import com.fitness.exercise.web.dto.TranslationRequest;
import com.fitness.exercise.web.dto.VideoLinkRequest;
import com.fitness.exercise.web.dto.VideoLinkResponse;
import com.fitness.exercise.web.validation.ValidExerciseNameValidator;
import java.util.LinkedHashSet;
import java.util.List;

final class ExerciseWebMapper {

    private ExerciseWebMapper() {
    }

    static CreateExerciseCommand toCreateCommand(ExerciseMutationRequest request, String languageTag) {
        return new CreateExerciseCommand(
                languageTag,
                ValidExerciseNameValidator.normalize(request.name()),
                request.description(),
                request.commonMistakes(),
                request.primaryMuscleGroupId(),
                new LinkedHashSet<>(request.secondaryMuscleGroupIds()),
                new LinkedHashSet<>(request.equipmentIds()),
                java.util.Objects.requireNonNull(request.measurementType(), "measurementType"),
                request.movementType(),
                request.character(),
                request.difficulty(),
                request.laterality(),
                request.imageMediaId(),
                request.videos().stream().map(ExerciseWebMapper::toVideoCommand).toList(),
                List.copyOf(request.alternativeExerciseIds())
        );
    }

    static UpdateExerciseCommand toUpdateCommand(ExerciseMutationRequest request) {
        return new UpdateExerciseCommand(
                ValidExerciseNameValidator.normalize(request.name()),
                request.description(),
                request.commonMistakes(),
                request.primaryMuscleGroupId(),
                new LinkedHashSet<>(request.secondaryMuscleGroupIds()),
                new LinkedHashSet<>(request.equipmentIds()),
                request.measurementType(),
                request.movementType(),
                request.character(),
                request.difficulty(),
                request.laterality(),
                request.imageMediaId(),
                request.videos().stream().map(ExerciseWebMapper::toVideoCommand).toList(),
                List.copyOf(request.alternativeExerciseIds())
        );
    }

    static ExerciseSearchQuery toSearchQuery(ExerciseSearchRequest request, String languageTag) {
        return new ExerciseSearchQuery(
                request.query(),
                request.muscleGroupId(),
                request.equipmentIds(),
                request.character(),
                request.difficulty(),
                request.ownOnly(),
                request.favoritesOnly(),
                languageTag
        );
    }

    static ExerciseListItem toListItem(com.fitness.exercise.internal.service.ExerciseListItem view) {
        return new ExerciseListItem(
                view.id(),
                view.name(),
                toMuscleGroup(view.primaryMuscleGroup()),
                view.equipment().stream().map(ExerciseWebMapper::toEquipment).toList(),
                view.imageMediaId(),
                view.favourite(),
                view.custom()
        );
    }

    static ExerciseCard toCard(ExerciseCardView view) {
        return new ExerciseCard(
                view.id(),
                view.name(),
                view.description(),
                view.commonMistakes(),
                toMuscleGroup(view.primaryMuscleGroup()),
                view.secondaryMuscles().stream().map(ExerciseWebMapper::toMuscleGroup).toList(),
                view.equipment().stream().map(ExerciseWebMapper::toEquipment).toList(),
                view.measurementType(),
                view.character(),
                view.movementType(),
                view.difficulty(),
                view.laterality(),
                view.imageMediaId(),
                view.videos().stream().map(ExerciseWebMapper::toVideo).toList(),
                view.alternatives().stream().map(ExerciseWebMapper::toAlternative).toList(),
                view.custom(),
                view.ownedByCurrentUser(),
                view.hidden(),
                view.favourite(),
                view.authorDeleted(),
                view.version()
        );
    }

    static MuscleGroupResponse toMuscleGroup(ReferenceView view) {
        return new MuscleGroupResponse(
                view.id(), view.code(), view.name(), view.bodyPart(), view.active(), view.orderIndex());
    }

    static EquipmentResponse toEquipment(ReferenceView view) {
        return new EquipmentResponse(view.id(), view.code(), view.name(), view.active(), view.orderIndex());
    }

    static ExerciseSubmissionResponse toSubmission(SubmissionView view) {
        return new ExerciseSubmissionResponse(
                view.id(),
                view.exerciseId(),
                view.authorUserId(),
                view.status(),
                view.reviewedBy(),
                view.reviewedAt(),
                view.rejectReason(),
                view.commonExerciseId(),
                view.createdAt(),
                view.version()
        );
    }

    static TranslationCommand toTranslationCommand(TranslationRequest request) {
        return new TranslationCommand(
                request.languageTag(),
                ValidExerciseNameValidator.normalize(request.name()),
                request.description(),
                request.commonMistakes()
        );
    }

    private static VideoCommand toVideoCommand(VideoLinkRequest request) {
        return new VideoCommand(request.url(), request.startSeconds(), request.title());
    }

    private static VideoLinkResponse toVideo(VideoView view) {
        return new VideoLinkResponse(
                view.id(),
                view.provider(),
                view.videoKey(),
                view.originalUrl(),
                view.startSeconds(),
                view.title()
        );
    }

    private static AlternativeExerciseResponse toAlternative(ExerciseSummary summary) {
        return new AlternativeExerciseResponse(
                summary.id(),
                summary.name(),
                summary.primaryMuscleGroupName(),
                summary.measurementType(),
                summary.imageMediaId(),
                summary.hidden()
        );
    }
}
