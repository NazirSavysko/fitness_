package com.fitness.exercise.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.api.event.ExerciseSubmissionCreated;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionService {

    private final CurrentUserProvider currentUsers;
    private final ExerciseStore exercises;
    private final ExerciseSubmissionStore submissions;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional
    public SubmissionView submit(UUID exerciseId) {
        CurrentUser user = verifiedUser();
        Exercise exercise = exercises.findOwnedById(exerciseId, user.userId())
                .orElseThrow(SubmissionService::exerciseNotFound);
        if (submissions.hasPending(exerciseId)) {
            throw new ConflictException(ErrorCode.SUBMISSION_ALREADY_PENDING,
                    "This exercise already has a pending submission");
        }
        Instant now = clock.instant();
        ExerciseSubmission submission;
        try {
            submission = submissions.save(new ExerciseSubmission(
                    UUID.randomUUID(), exercise, user.userId(), now));
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.SUBMISSION_INVALID_STATE, exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(ErrorCode.SUBMISSION_ALREADY_PENDING,
                    "This exercise already has a pending submission");
        }
        events.publishEvent(new ExerciseSubmissionCreated(
                UUID.randomUUID(), submission.getId(), exerciseId, user.userId(), now));
        log.info("Exercise submission {} was created", submission.getId());
        return ExerciseMapper.toSubmission(submission);
    }

    @Transactional
    public SubmissionView withdraw(UUID submissionId, long expectedVersion) {
        CurrentUser user = verifiedUser();
        ExerciseSubmission submission = submissions.findOwned(submissionId, user.userId())
                .orElseThrow(SubmissionService::submissionNotFound);
        ExerciseVersionChecks.require(submission.version(), expectedVersion);
        try {
            submission.withdraw(user.userId(), clock.instant());
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.SUBMISSION_INVALID_STATE, exception.getMessage());
        }
        submissions.save(submission);
        return ExerciseMapper.toSubmission(submission);
    }

    @Transactional(readOnly = true)
    public SubmissionView getMine(UUID submissionId) {
        CurrentUser user = verifiedUser();
        return submissions.findOwned(submissionId, user.userId())
                .map(ExerciseMapper::toSubmission)
                .orElseThrow(SubmissionService::submissionNotFound);
    }

    @Transactional(readOnly = true)
    public Page<SubmissionView> listMine(Pageable pageable) {
        CurrentUser user = verifiedUser();
        return submissions.findMine(user.userId(), submissionPage(pageable))
                .map(ExerciseMapper::toSubmission);
    }

    private CurrentUser verifiedUser() {
        return ExerciseAccessRules.requireVerified(currentUsers.requireCurrentUser());
    }

    static Pageable submissionPage(Pageable requested) {
        int size = Math.max(1, Math.min(requested.getPageSize(), 100));
        return PageRequest.of(Math.max(0, requested.getPageNumber()), size,
                Sort.by("createdAt").descending().and(Sort.by("id").descending()));
    }

    static NotFoundException submissionNotFound() {
        return new NotFoundException(ErrorCode.SUBMISSION_NOT_FOUND, "Exercise submission was not found");
    }

    private static NotFoundException exerciseNotFound() {
        return new NotFoundException(ErrorCode.EXERCISE_NOT_FOUND, "Exercise was not found");
    }
}
