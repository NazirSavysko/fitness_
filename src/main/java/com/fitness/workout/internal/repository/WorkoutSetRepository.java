package com.fitness.workout.internal.repository;

import com.fitness.workout.internal.domain.WorkoutSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WorkoutSetRepository extends JpaRepository<WorkoutSet, UUID> {

    /** Level four of the bounded session read: every step of every set. */
    @Query("""
            SELECT DISTINCT recordedSet
              FROM WorkoutSet recordedSet
              LEFT JOIN FETCH recordedSet.steps
             WHERE recordedSet.exercise.block.session.id = :sessionId
            """)
    List<WorkoutSet> findSetsWithSteps(@Param("sessionId") UUID sessionId);

    /** Level five: the videos hanging off those sets. */
    @Query("""
            SELECT DISTINCT recordedSet
              FROM WorkoutSet recordedSet
              LEFT JOIN FETCH recordedSet.videos
             WHERE recordedSet.exercise.block.session.id = :sessionId
            """)
    List<WorkoutSet> findSetsWithVideos(@Param("sessionId") UUID sessionId);

    /** docs/11 §11.3: the per-month video allowance. */
    @Query("""
            SELECT COUNT(video)
              FROM WorkoutSet recordedSet
              JOIN recordedSet.videos video
             WHERE recordedSet.exercise.block.session.userId = :userId
               AND video.requestedAt >= :since
            """)
    long countVideosSince(@Param("userId") UUID userId, @Param("since") Instant since);

    /**
     * Whose video this is, resolved back up to the session that owns it. Asked by {@code chat}
     * through its port before letting anybody comment on it.
     */
    @Query("""
            SELECT recordedSet.exercise.block.session.userId
              FROM WorkoutSet recordedSet
              JOIN recordedSet.videos video
             WHERE video.id = :videoId
            """)
    List<UUID> findVideoOwner(@Param("videoId") UUID videoId);
}
