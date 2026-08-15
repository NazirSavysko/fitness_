package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanBlock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PlanBlockRepository extends JpaRepository<PlanBlock, UUID> {

    @Query("SELECT block.day.plan.id FROM PlanBlock block WHERE block.id = :blockId")
    Optional<UUID> findPlanId(@Param("blockId") UUID blockId);

    @Query("SELECT block.day.id FROM PlanBlock block WHERE block.id = :blockId")
    Optional<UUID> findDayId(@Param("blockId") UUID blockId);

    /** Level three of the bounded tree read: every exercise of every block of one plan. */
    @Query("""
            SELECT DISTINCT block
              FROM PlanBlock block
              LEFT JOIN FETCH block.exercises
             WHERE block.day.plan.id = :planId
            """)
    List<PlanBlock> findBlocksWithExercises(@Param("planId") UUID planId);
}
