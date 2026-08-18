package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanBlockExercise;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PlanBlockExerciseRepository extends JpaRepository<PlanBlockExercise, UUID> {

    @Query("SELECT exercise.block.day.plan.id FROM PlanBlockExercise exercise WHERE exercise.id = :id")
    Optional<UUID> findPlanId(@Param("id") UUID planExerciseId);

    /** docs/04 §4.7: is this catalogue exercise the planned movement of anything? */
    boolean existsByExerciseId(UUID exerciseId);

    /** The same question for the alternatives list, which is a collection table of its own. */
    @Query("""
            SELECT COUNT(exercise) > 0
              FROM PlanBlockExercise exercise
              JOIN exercise.alternativeExerciseIds alternativeId
             WHERE alternativeId = :exerciseId
            """)
    boolean existsByAlternativeExerciseId(@Param("exerciseId") UUID exerciseId);

    @Query("SELECT exercise.block.day.id FROM PlanBlockExercise exercise WHERE exercise.id = :id")
    Optional<UUID> findDayId(@Param("id") UUID planExerciseId);

    /** Level four of the bounded tree read: every planned set of one plan. */
    @Query("""
            SELECT DISTINCT exercise
              FROM PlanBlockExercise exercise
              LEFT JOIN FETCH exercise.sets
             WHERE exercise.block.day.plan.id = :planId
            """)
    List<PlanBlockExercise> findExercisesWithSets(@Param("planId") UUID planId);

    /** Level five, part one: the alternative exercise list, which is a collection of its own. */
    @Query("""
            SELECT DISTINCT exercise
              FROM PlanBlockExercise exercise
              LEFT JOIN FETCH exercise.alternativeExerciseIds
             WHERE exercise.block.day.plan.id = :planId
            """)
    List<PlanBlockExercise> findExercisesWithAlternatives(@Param("planId") UUID planId);
}
