package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Exercise;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExerciseRepository extends JpaRepository<Exercise, UUID>, JpaSpecificationExecutor<Exercise> {

    Optional<Exercise> findByExternalId(String externalId);

    long countByExternalIdIsNotNull();

    /** How big the common catalogue is, for the metrics of docs/13 §13.1. */
    long countByCustomFalseAndHiddenFalse();

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                  FROM exercise_data.exercise_alternative
                 WHERE alternative_exercise_id = :exerciseId
            )
            """, nativeQuery = true)
    boolean hasInboundAlternativeReference(@Param("exerciseId") UUID exerciseId);

    /** The personal exercises of one author, for account deletion (docs/21 §21.1). */
    @Query("""
            SELECT exercise.id
              FROM Exercise exercise
             WHERE exercise.custom = TRUE AND exercise.ownerUserId = :ownerUserId
             ORDER BY exercise.id ASC
            """)
    List<UUID> findCustomIdsOwnedBy(@Param("ownerUserId") UUID ownerUserId);
}
