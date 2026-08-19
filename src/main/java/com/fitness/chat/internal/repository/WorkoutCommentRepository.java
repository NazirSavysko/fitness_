package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.WorkoutComment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Comments a trainer left on a client's session (docs/10 §10.4).
 *
 * <p>A top-level interface, like every other repository here. These two lived as interfaces nested
 * inside a {@code final class CommentRepositories}, which reads tidily and is invisible to Spring
 * Data's scanning: the context failed to start with "No qualifying bean of type
 * CommentRepositories$WorkoutComments".
 */
interface WorkoutCommentRepository extends JpaRepository<WorkoutComment, UUID> {

    List<WorkoutComment> findByWorkoutSessionIdOrderByCreatedAtAsc(UUID workoutSessionId);

    /**
     * The counts behind the "commented" marker on the trainer's session list, in one statement
     * for the whole page. Deleted comments do not count — a marker pointing at a tombstone
     * would send the trainer to look at nothing.
     */
    @Query("""
            SELECT comment.workoutSessionId, COUNT(comment)
              FROM WorkoutComment comment
             WHERE comment.workoutSessionId IN :sessionIds
               AND comment.deleted = FALSE
             GROUP BY comment.workoutSessionId
            """)
    List<Object[]> countBySession(@Param("sessionIds") Collection<UUID> sessionIds);

    List<WorkoutComment> findByTrainerUserIdAndDeletedFalse(UUID trainerUserId);
}
