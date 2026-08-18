package com.fitness.exercise.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.api.event.ExerciseDeleted;
import com.fitness.exercise.api.event.ExerciseSubmissionReviewed;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.spi.ExerciseUsageSource;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExerciseAdminService {

    private final CurrentUserProvider currentUsers;
    private final ExerciseStore exercises;
    private final ExerciseSubmissionStore submissions;
    private final ExerciseMutationSupport mutations;
    private final ExerciseUsage usage;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public ExerciseCardView getCommonCard(UUID exerciseId, String languageTag) {
        CurrentUser administrator = administrator();
        Exercise exercise = requireCommon(exerciseId);
        return mutations.card(exercise, administrator.userId(), languageTag);
    }

    @Transactional
    public ExerciseCardView createCommon(CreateExerciseCommand command) {
        CurrentUser administrator = administrator();
        try {
            Exercise exercise = exercises.save(mutations.createCommon(administrator.userId(), command));
            return mutations.card(exercise, administrator.userId(), command.baseLanguage());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    @Transactional
    public ExerciseCardView updateCommon(
            UUID exerciseId,
            UpdateExerciseCommand command,
            long expectedVersion,
            String languageTag
    ) {
        CurrentUser administrator = administrator();
        Exercise exercise = requireCommon(exerciseId);
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        try {
            mutations.update(exercise, command, administrator.userId(), true);
            exercises.saveAndFlush(exercise);
            return mutations.card(exercise, administrator.userId(), languageTag);
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    @Transactional
    public ExerciseCardView hideCommon(UUID exerciseId, long expectedVersion, String languageTag) {
        return changeHidden(exerciseId, expectedVersion, true, languageTag);
    }

    @Transactional
    public ExerciseCardView restoreCommon(UUID exerciseId, long expectedVersion, String languageTag) {
        return changeHidden(exerciseId, expectedVersion, false, languageTag);
    }

    @Transactional
    public void deleteCommon(UUID exerciseId, long expectedVersion) {
        administrator();
        Exercise exercise = requireCommon(exerciseId);
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        Set<ExerciseUsageSource> sources = usage.sourcesUsing(exerciseId);
        boolean referenced = !sources.isEmpty()
                || submissions.hasAny(exerciseId)
                || exercises.hasInboundAlternativeReference(exerciseId);
        try {
            exercise.requireDeletable(referenced);
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.EXERCISE_IN_USE,
                    ExerciseUsageReport.refusal(sources));
        }
        exercises.delete(exercise);
        events.publishEvent(new ExerciseDeleted(UUID.randomUUID(), exerciseId, clock.instant()));
        log.info("Common exercise {} was physically deleted", exerciseId);
    }

    @Transactional(readOnly = true)
    public Page<SubmissionView> listPending(Pageable pageable) {
        administrator();
        return submissions.findPending(SubmissionService.submissionPage(pageable))
                .map(ExerciseMapper::toSubmission);
    }

    /** The submission is the sole capability granting an administrator access to personal content. */
    @Transactional(readOnly = true)
    public SubmissionReviewView getSubmittedExercise(UUID submissionId, String languageTag) {
        CurrentUser administrator = administrator();
        ExerciseSubmission submission = submissions.findSubmittedForReview(submissionId)
                .orElseThrow(SubmissionService::submissionNotFound);
        return new SubmissionReviewView(
                ExerciseMapper.toSubmission(submission),
                mutations.card(submission.getExercise(), administrator.userId(), languageTag)
        );
    }

    @Transactional
    public SubmissionView review(
            UUID submissionId,
            SubmissionReviewDecision decision,
            long expectedVersion
    ) {
        CurrentUser administrator = administrator();
        ExerciseSubmission submission = submissions.findSubmittedForReview(submissionId)
                .orElseThrow(SubmissionService::submissionNotFound);
        ExerciseVersionChecks.require(submission.version(), expectedVersion);
        Instant now = clock.instant();
        UUID commonId = null;
        try {
            switch (decision) {
                case SubmissionReviewDecision.Accepted ignored -> {
                    Exercise common = submission.getExercise().copyAsCommon(UUID.randomUUID(), now);
                    List<Exercise> commonAlternatives = submission.getExercise().alternatives().stream()
                            .filter(alternative -> !alternative.isCustom() && !alternative.isHidden())
                            .toList();
                    common.replaceAlternatives(commonAlternatives, now);
                    exercises.save(common);
                    submission.accept(administrator.userId(), common, now);
                    commonId = common.getId();
                }
                case SubmissionReviewDecision.Rejected rejected ->
                        submission.reject(administrator.userId(), rejected.reason(), now);
            }
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.SUBMISSION_INVALID_STATE, exception.getMessage());
        }
        submissions.save(submission);
        events.publishEvent(new ExerciseSubmissionReviewed(
                UUID.randomUUID(), submission.getId(), submission.getExercise().getId(),
                submission.getAuthorUserId(), submission.getStatus().name(), commonId, now));
        log.info("Exercise submission {} was reviewed with outcome {}",
                submission.getId(), submission.getStatus());
        return ExerciseMapper.toSubmission(submission);
    }

    @Transactional
    public ExerciseCardView upsertTranslation(
            UUID exerciseId,
            TranslationCommand command,
            long expectedVersion
    ) {
        CurrentUser administrator = administrator();
        Exercise exercise = requireCommon(exerciseId);
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        try {
            exercise.upsertTranslation(
                    command.languageTag(), command.name(), command.description(),
                    command.commonMistakes(), clock.instant());
            exercises.saveAndFlush(exercise);
            return mutations.card(exercise, administrator.userId(), command.languageTag());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    private ExerciseCardView changeHidden(
            UUID exerciseId,
            long expectedVersion,
            boolean hide,
            String languageTag
    ) {
        CurrentUser administrator = administrator();
        Exercise exercise = requireCommon(exerciseId);
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        try {
            if (hide) {
                exercise.hide(clock.instant());
            } else {
                exercise.restore(clock.instant());
            }
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT, exception.getMessage());
        }
        exercises.saveAndFlush(exercise);
        return mutations.card(exercise, administrator.userId(), languageTag);
    }

    private CurrentUser administrator() {
        return ExerciseAccessRules.requireAdministrator(currentUsers.requireCurrentUser());
    }

    private Exercise requireCommon(UUID exerciseId) {
        return exercises.findCommonById(exerciseId).orElseThrow(() ->
                new NotFoundException(ErrorCode.EXERCISE_NOT_FOUND, "Exercise was not found"));
    }

    private static BadRequestException invalid(IllegalArgumentException exception) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, exception.getMessage());
    }
}
