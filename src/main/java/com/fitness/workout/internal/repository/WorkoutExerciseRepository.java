package com.fitness.workout.internal.repository;

import com.fitness.workout.internal.domain.WorkoutExercise;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WorkoutExerciseRepository extends JpaRepository<WorkoutExercise, UUID> {

    /** Level three of the bounded session read: every set of every exercise. */
    @Query("""
            SELECT DISTINCT exercise
              FROM WorkoutExercise exercise
              LEFT JOIN FETCH exercise.sets
             WHERE exercise.block.session.id = :sessionId
            """)
    List<WorkoutExercise> findExercisesWithSets(@Param("sessionId") UUID sessionId);

    /**
     * Answers {@code exercise}'s usage port. An exercise that appears in any recorded session can
     * never be physically deleted, because the history would stop being readable (docs/14 §14.6).
     */
    @Query("""
            SELECT CASE WHEN COUNT(exercise) > 0 THEN TRUE ELSE FALSE END
              FROM WorkoutExercise exercise
             WHERE exercise.exerciseId = :exerciseId
            """)
    boolean existsForExercise(@Param("exerciseId") UUID exerciseId);
}
