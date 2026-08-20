package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.domain.SubmissionStatus;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ExerciseSubmissionStore {

    private final ExerciseSubmissionRepository repository;

    public boolean hasPending(UUID exerciseId) {
        return repository.existsByExerciseIdAndStatus(exerciseId, SubmissionStatus.PENDING);
    }

    public boolean hasAny(UUID exerciseId) {
        return repository.existsByExerciseId(exerciseId)
                || repository.existsByCreatedCommonExerciseId(exerciseId);
    }

    public ExerciseSubmission save(ExerciseSubmission submission) {
        return repository.saveAndFlush(submission);
    }

    public Optional<ExerciseSubmission> findOwned(UUID submissionId, UUID authorUserId) {
        return repository.findByIdAndAuthorUserId(submissionId, authorUserId);
    }

    /** Admin access is deliberately limited to user-submitted rows, never arbitrary personal exercises. */
    public Optional<ExerciseSubmission> findSubmittedForReview(UUID submissionId) {
        return repository.findById(submissionId);
    }

    public Page<ExerciseSubmission> findMine(UUID authorUserId, Pageable pageable) {
        return repository.findAllByAuthorUserId(authorUserId, pageable);
    }

    public long countPending() {
        return repository.countByStatus(SubmissionStatus.PENDING);
    }

    public Page<ExerciseSubmission> findPending(Pageable pageable) {
        return repository.findAllByStatus(SubmissionStatus.PENDING, pageable);
    }

    /** Account deletion, docs/21 §21.1: the proposals this person made go with the account. */
    public int deleteAllOfAuthor(UUID authorUserId) {
        return repository.deleteAllOfAuthor(authorUserId);
    }
}
