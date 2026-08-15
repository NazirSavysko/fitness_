package com.fitness.workout.internal.repository;

import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.WorkoutSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, UUID> {

    /**
     * Takes a row lock before ingestion. Ten phones coming out of a tunnel at once all submit the
     * same session; the first one through creates it and the rest queue here rather than racing.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT session FROM WorkoutSession session WHERE session.id = :sessionId")
    Optional<WorkoutSession> findByIdForUpdate(@Param("sessionId") UUID sessionId);

    Optional<WorkoutSession> findByUserIdAndStatus(UUID userId, WorkoutStatus status);

    @Query("""
            SELECT session.id
              FROM WorkoutSession session
             WHERE session.userId = :userId AND session.status = :status
            """)
    List<UUID> findIdsByUserAndStatus(@Param("userId") UUID userId, @Param("status") WorkoutStatus status);

    Page<WorkoutSession> findByUserIdAndStatusIn(
            UUID userId, Collection<WorkoutStatus> statuses, Pageable pageable);

    /** Level one of the bounded session read: the session and its blocks. */
    @Query("""
            SELECT DISTINCT session
              FROM WorkoutSession session
              LEFT JOIN FETCH session.blocks
             WHERE session.id = :sessionId
            """)
    Optional<WorkoutSession> findTreeRoot(@Param("sessionId") UUID sessionId);

    @Query("""
            SELECT session.id
              FROM WorkoutSession session
             WHERE session.status = :status AND session.startedAt <= :cutoff
             ORDER BY session.startedAt ASC
            """)
    List<UUID> findStaleSessionIds(
            @Param("status") WorkoutStatus status, @Param("cutoff") Instant cutoff, Pageable pageable);

    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.userId = :userId AND session.planId = :planId
            """)
    long countByPlan(@Param("userId") UUID userId, @Param("planId") UUID planId);

    @Query("SELECT COUNT(session) FROM WorkoutSession session WHERE session.planId = :planId")
    long countForPlan(@Param("planId") UUID planId);

    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.planDayId = :planDayId AND session.status = :status
            """)
    long countForPlanDayWithStatus(
            @Param("planDayId") UUID planDayId, @Param("status") WorkoutStatus status);
}
