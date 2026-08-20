package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.domain.SubmissionStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExerciseSubmissionRepository extends JpaRepository<ExerciseSubmission, UUID> {

    boolean existsByExerciseIdAndStatus(UUID exerciseId, SubmissionStatus status);

    boolean existsByExerciseId(UUID exerciseId);

    boolean existsByCreatedCommonExerciseId(UUID exerciseId);

    Optional<ExerciseSubmission> findByIdAndAuthorUserId(UUID id, UUID authorUserId);

    Page<ExerciseSubmission> findAllByAuthorUserId(UUID authorUserId, Pageable pageable);

    Page<ExerciseSubmission> findAllByStatus(SubmissionStatus status, Pageable pageable);

    /** How many proposals are waiting for a decision (docs/13 §13.1). */
    long countByStatus(SubmissionStatus status);

    /**
     * Proposals this person made, removed with the account (docs/21 §21.1).
     *
     * <p>They also have to go before their exercises can be: a submission keys into the catalogue
     * without a cascade, so a surviving row would block the delete.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ExerciseSubmission submission where submission.authorUserId = :authorUserId")
    int deleteAllOfAuthor(@Param("authorUserId") UUID authorUserId);
}
