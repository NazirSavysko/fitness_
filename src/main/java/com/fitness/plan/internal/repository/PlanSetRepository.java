package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanSet;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PlanSetRepository extends JpaRepository<PlanSet, UUID> {

    /** Level five, part two: every step of every planned set of one plan. */
    @Query("""
            SELECT DISTINCT planSet
              FROM PlanSet planSet
              LEFT JOIN FETCH planSet.steps
             WHERE planSet.blockExercise.block.day.plan.id = :planId
            """)
    List<PlanSet> findSetsWithSteps(@Param("planId") UUID planId);
}
