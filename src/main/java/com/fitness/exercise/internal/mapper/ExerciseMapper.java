package com.fitness.exercise.internal.mapper;

import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.domain.ExerciseTranslation;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.service.ExerciseCardView;
import com.fitness.exercise.internal.service.ExerciseListItem;
import com.fitness.exercise.internal.service.ReferenceView;
import com.fitness.exercise.internal.service.SubmissionView;
import com.fitness.exercise.internal.service.VideoView;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public final class ExerciseMapper {

    private ExerciseMapper() {
    }

    public static ExerciseSummary toSummary(Exercise exercise, String languageTag) {
        LocalizedContent content = localized(exercise, languageTag);
        return new ExerciseSummary(
                exercise.getId(),
                content.name(),
                exercise.getPrimaryMuscle().getName(),
                exercise.getMeasurementType(),
                exercise.getCharacter(),
                exercise.getImageMediaId(),
                exercise.isHidden()
        );
    }

    public static ExerciseListItem toListItem(
            Exercise exercise,
            String languageTag,
            boolean favourite
    ) {
        return new ExerciseListItem(
                exercise.getId(),
                localized(exercise, languageTag).name(),
                reference(exercise.getPrimaryMuscle()),
                exercise.equipment().stream()
                        .sorted(referenceOrder())
                        .map(ExerciseMapper::reference)
                        .toList(),
                exercise.getImageMediaId(),
                favourite,
                exercise.isCustom()
        );
    }

    public static ExerciseCardView toCard(
            Exercise exercise,
            String languageTag,
            boolean favourite,
            boolean ownedByCurrentUser,
            Collection<Exercise> visibleAlternatives
    ) {
        LocalizedContent content = localized(exercise, languageTag);
        Map<UUID, Exercise> alternativesById = visibleAlternatives.stream()
                .collect(Collectors.toMap(Exercise::getId, Function.identity()));
        List<ExerciseSummary> alternatives = exercise.alternatives().stream()
                .map(alternative -> alternativesById.get(alternative.getId()))
                .filter(java.util.Objects::nonNull)
                .map(alternative -> toSummary(alternative, languageTag))
                .toList();
        return new ExerciseCardView(
                exercise.getId(),
                content.name(),
                content.description(),
                content.commonMistakes(),
                reference(exercise.getPrimaryMuscle()),
                exercise.secondaryMuscles().stream()
                        .sorted(Comparator.comparingInt(MuscleGroup::getOrderIndex)
                                .thenComparing(MuscleGroup::getId))
                        .map(ExerciseMapper::reference)
                        .toList(),
                exercise.equipment().stream()
                        .sorted(referenceOrder())
                        .map(ExerciseMapper::reference)
                        .toList(),
                exercise.getMeasurementType(),
                exercise.getMovementType(),
                exercise.getCharacter(),
                exercise.getDifficulty(),
                exercise.getLaterality(),
                exercise.getImageMediaId(),
                exercise.videoLinks().stream()
                        .sorted(Comparator.comparingInt(video -> video.getOrderIndex()))
                        .map(video -> new VideoView(
                                video.getId(), video.getOriginalUrl(), video.getProvider(), video.getVideoKey(),
                                video.getStartSeconds(), video.getTitle()))
                        .toList(),
                alternatives,
                favourite,
                exercise.isCustom(),
                ownedByCurrentUser,
                exercise.isHidden(),
                exercise.isAuthorDeleted(),
                exercise.version()
        );
    }

    public static SubmissionView toSubmission(ExerciseSubmission submission) {
        return new SubmissionView(
                submission.getId(),
                submission.getExercise().getId(),
                submission.getAuthorUserId(),
                submission.getStatus(),
                submission.getReviewedBy(),
                submission.getReviewedAt(),
                submission.getRejectReason(),
                submission.getCreatedCommonExercise() == null
                        ? null : submission.getCreatedCommonExercise().getId(),
                submission.getCreatedAt(),
                submission.version()
        );
    }

    public static String localizedName(Exercise exercise, String languageTag) {
        return localized(exercise, languageTag).name();
    }

    private static LocalizedContent localized(Exercise exercise, String requestedLanguage) {
        String language = requestedLanguage == null || requestedLanguage.isBlank()
                ? exercise.getBaseLanguage()
                : requestedLanguage.trim();
        ExerciseTranslation translation = exercise.translations().stream()
                .filter(item -> item.languageTag().equalsIgnoreCase(language))
                .findFirst()
                .orElse(null);
        if (translation == null) {
            return new LocalizedContent(
                    exercise.getName(), exercise.getDescription(), exercise.getCommonMistakes());
        }
        return new LocalizedContent(
                blankToFallback(translation.getName(), exercise.getName()),
                nullableFallback(translation.getDescription(), exercise.getDescription()),
                nullableFallback(translation.getCommonMistakes(), exercise.getCommonMistakes())
        );
    }

    private static ReferenceView reference(MuscleGroup group) {
        return new ReferenceView(
                group.getId(), group.getCode(), group.getName(), group.getBodyPart(),
                group.isActive(), group.getOrderIndex());
    }

    private static ReferenceView reference(Equipment item) {
        return new ReferenceView(
                item.getId(), item.getCode(), item.getName(), null,
                item.isActive(), item.getOrderIndex());
    }

    private static Comparator<Equipment> referenceOrder() {
        return Comparator.comparingInt(Equipment::getOrderIndex).thenComparing(Equipment::getId);
    }

    private static String blankToFallback(String candidate, String fallback) {
        return candidate == null || candidate.isBlank() ? fallback : candidate;
    }

    private static @Nullable String nullableFallback(
            @Nullable String candidate,
            @Nullable String fallback
    ) {
        return candidate == null || candidate.isBlank() ? fallback : candidate;
    }

    private record LocalizedContent(
            String name,
            @Nullable String description,
            @Nullable String commonMistakes
    ) {
    }
}
