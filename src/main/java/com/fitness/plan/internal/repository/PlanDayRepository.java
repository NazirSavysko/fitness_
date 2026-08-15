package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanDay;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PlanDayRepository extends JpaRepository<PlanDay, UUID> {

    @Query("SELECT day.plan.id FROM PlanDay day WHERE day.id = :dayId")
    Optional<UUID> findPlanId(@Param("dayId") UUID dayId);

    /** Level two of the bounded tree read: every block of every day of one plan. */
    @Query("""
            SELECT DISTINCT day
              FROM PlanDay day
              LEFT JOIN FETCH day.blocks
             WHERE day.plan.id = :planId
            """)
    List<PlanDay> findDaysWithBlocks(@Param("planId") UUID planId);
}
