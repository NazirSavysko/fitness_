package com.fitness.workout.internal.repository;

import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.WorkoutSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.jspecify.annotations.Nullable;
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

    /**
     * The history list. Every column it reads is on the session row itself; the only thing that
     * reaches further is the optional exercise filter, and that is an EXISTS test rather than a
     * join that would multiply the page.
     */
    @Query("""
            SELECT session
              FROM WorkoutSession session
             WHERE session.userId = :userId
               AND session.status IN :statuses
               AND (:from IS NULL OR session.workoutDate >= :from)
               AND (:to IS NULL OR session.workoutDate <= :to)
               AND (:exerciseId IS NULL OR EXISTS (
                       SELECT 1
                         FROM WorkoutExercise exercise
                        WHERE exercise.block.session = session
                          AND exercise.exerciseId = :exerciseId))
            """)
    Page<WorkoutSession> findHistory(
            @Param("userId") UUID userId,
            @Param("statuses") Collection<WorkoutStatus> statuses,
            @Param("from") @Nullable LocalDate from,
            @Param("to") @Nullable LocalDate to,
            @Param("exerciseId") @Nullable UUID exerciseId,
            Pageable pageable);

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

    /**
     * How many recorded sessions one person has, for the account card of docs/13 §13.1.
     *
     * <p>A number, never a list. An administrator may know that somebody trains; what they did is
     * fitness data and docs/13 §13.2 puts it out of reach.
     */
    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.userId = :userId AND session.status IN :statuses
            """)
    long countOfUser(
            @Param("userId") UUID userId, @Param("statuses") Collection<WorkoutStatus> statuses);

    /**
     * How many sessions the whole installation holds.
     *
     * <p>Two methods rather than one with a nullable date. A null bound for a parameter PostgreSQL
     * cannot type ends the statement with "could not determine data type", so "no filter" is
     * expressed by not having the clause at all.
     */
    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.status IN :statuses
            """)
    long countAll(@Param("statuses") Collection<WorkoutStatus> statuses);

    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.status IN :statuses
               AND session.startedAt >= :since
            """)
    long countAllSince(
            @Param("statuses") Collection<WorkoutStatus> statuses, @Param("since") Instant since);

    /** Every session that counts towards history, oldest first, for the backfill to replay. */
    @Query("""
            SELECT session.id
              FROM WorkoutSession session
             WHERE session.status IN :statuses
             ORDER BY session.startedAt ASC, session.id ASC
            """)
    List<UUID> findRecordedSessionIds(
            @Param("statuses") Collection<WorkoutStatus> statuses, Pageable pageable);

    @Query("""
            SELECT session.id
              FROM WorkoutSession session
             WHERE session.userId = :userId AND session.status IN :statuses
             ORDER BY session.startedAt ASC, session.id ASC
            """)
    List<UUID> findRecordedSessionIdsOfUser(
            @Param("userId") UUID userId, @Param("statuses") Collection<WorkoutStatus> statuses);

    @Query("""
            SELECT COUNT(session)
              FROM WorkoutSession session
             WHERE session.planDayId = :planDayId AND session.status = :status
            """)
    long countForPlanDayWithStatus(
            @Param("planDayId") UUID planDayId, @Param("status") WorkoutStatus status);

    /**
     * Every session this person recorded, for docs/21 §21.1. Blocks, exercises, sets, steps and
     * attached video rows follow through the cascades declared in the schema.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM WorkoutSession session WHERE session.userId = :userId")
    int deleteAllOfUser(@Param("userId") UUID userId);

    /**
     * When each of these people last trained, in one query rather than one per client, so the daily
     * inactivity sweep does not turn into a query per coaching pair.
     */
    @Query("""
            SELECT session.userId, MAX(session.startedAt)
              FROM WorkoutSession session
             WHERE session.userId IN :userIds AND session.status IN :statuses
             GROUP BY session.userId
            """)
    List<Object[]> findLastWorkoutAt(
            @Param("userIds") Collection<UUID> userIds,
            @Param("statuses") Collection<WorkoutStatus> statuses);

    /**
     * Session-to-owner for a list of sessions at once, so a caller filtering two hundred
     * identifiers does it in one statement rather than two hundred.
     */
    @Query("""
            SELECT session.id, session.userId
              FROM WorkoutSession session
             WHERE session.id IN :sessionIds
               AND session.status IN :statuses
            """)
    List<Object[]> findOwners(
            @Param("sessionIds") Collection<UUID> sessionIds,
            @Param("statuses") Collection<WorkoutStatus> statuses);
}
