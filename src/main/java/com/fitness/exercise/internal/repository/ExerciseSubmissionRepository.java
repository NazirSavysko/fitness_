package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.domain.SubmissionStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface ExerciseSubmissionRepository extends JpaRepository<ExerciseSubmission, UUID> {

    boolean existsByExerciseIdAndStatus(UUID exerciseId, SubmissionStatus status);

    boolean existsByExerciseId(UUID exerciseId);

    boolean existsByCreatedCommonExerciseId(UUID exerciseId);

    Optional<ExerciseSubmission> findByIdAndAuthorUserId(UUID id, UUID authorUserId);

    Page<ExerciseSubmission> findAllByAuthorUserId(UUID authorUserId, Pageable pageable);

    Page<ExerciseSubmission> findAllByStatus(SubmissionStatus status, Pageable pageable);
}
