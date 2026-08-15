package com.fitness.plan.internal.repository;

import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanStatus;
import com.fitness.plan.internal.domain.TrainingPlan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TrainingPlanRepository extends JpaRepository<TrainingPlan, UUID> {

    Optional<TrainingPlan> findByOwnerUserIdAndStatus(UUID ownerUserId, PlanStatus status);

    Page<TrainingPlan> findByOwnerUserIdAndKind(UUID ownerUserId, PlanKind kind, Pageable pageable);

    Page<TrainingPlan> findByAuthorUserIdAndKind(UUID authorUserId, PlanKind kind, Pageable pageable);

    /**
     * Level one of the bounded tree read: the plan and its days. Each level is fetched by its own
     * query rather than by one join across five levels, which would multiply rows instead of
     * loading them.
     */
    @Query("""
            SELECT DISTINCT plan
              FROM TrainingPlan plan
              LEFT JOIN FETCH plan.days
             WHERE plan.id = :planId
            """)
    Optional<TrainingPlan> findTreeRoot(@Param("planId") UUID planId);

    @Query("SELECT plan.id FROM TrainingPlan plan WHERE plan.ownerUserId = :ownerUserId AND plan.status = :status")
    List<UUID> findIdsByOwnerAndStatus(@Param("ownerUserId") UUID ownerUserId, @Param("status") PlanStatus status);
}
