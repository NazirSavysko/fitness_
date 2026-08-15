package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Exercise;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExerciseRepository extends JpaRepository<Exercise, UUID>, JpaSpecificationExecutor<Exercise> {

    Optional<Exercise> findByExternalId(String externalId);

    long countByExternalIdIsNotNull();

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                  FROM exercise_data.exercise_alternative
                 WHERE alternative_exercise_id = :exerciseId
            )
            """, nativeQuery = true)
    boolean hasInboundAlternativeReference(@Param("exerciseId") UUID exerciseId);
}
