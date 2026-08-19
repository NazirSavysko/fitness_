package com.fitness.chat.internal.repository;

import com.fitness.chat.internal.domain.VideoComment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Comments a trainer left on a client's video (docs/10 §10.4). */
interface VideoCommentRepository extends JpaRepository<VideoComment, UUID> {

    List<VideoComment> findByWorkoutVideoIdOrderByCreatedAtAsc(UUID workoutVideoId);

    List<VideoComment> findByTrainerUserIdAndDeletedFalse(UUID trainerUserId);
}
