package com.fitness.workout.internal.repository;

import com.fitness.workout.internal.domain.WorkoutBlock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WorkoutBlockRepository extends JpaRepository<WorkoutBlock, UUID> {

    /** Level two of the bounded session read: every exercise of every block. */
    @Query("""
            SELECT DISTINCT block
              FROM WorkoutBlock block
              LEFT JOIN FETCH block.exercises
             WHERE block.session.id = :sessionId
            """)
    List<WorkoutBlock> findBlocksWithExercises(@Param("sessionId") UUID sessionId);
}
