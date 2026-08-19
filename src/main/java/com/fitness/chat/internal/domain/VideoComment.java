package com.fitness.chat.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A trainer's comment on one video (docs/10 §10.1). Same rules as {@link WorkoutComment}: written
 * only by an active trainer, kept by the client afterwards.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "video_comment")
public class VideoComment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "workout_video_id", nullable = false, updatable = false)
    private UUID workoutVideoId;

    @Column(name = "client_user_id", nullable = false, updatable = false)
    private UUID clientUserId;

    @Column(name = "trainer_user_id", nullable = false, updatable = false)
    private UUID trainerUserId;

    @Nullable
    @Column(name = "body", length = ChatLimits.MAX_COMMENT_LENGTH)
    private String body;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected VideoComment() {
    }

    public VideoComment(
            UUID workoutVideoId, UUID clientUserId, UUID trainerUserId, String body, Instant now) {
        this.id = UUID.randomUUID();
        this.workoutVideoId = Objects.requireNonNull(workoutVideoId, "workoutVideoId");
        this.clientUserId = Objects.requireNonNull(clientUserId, "clientUserId");
        this.trainerUserId = Objects.requireNonNull(trainerUserId, "trainerUserId");
        this.body = ChatLimits.requiredBody(body, ChatLimits.MAX_COMMENT_LENGTH);
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    public void softDelete() {
        deleted = true;
        body = null;
    }

    public boolean writtenBy(UUID candidate) {
        return trainerUserId.equals(candidate);
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof VideoComment comment && id != null && id.equals(comment.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "VideoComment{id=" + id + ", workoutVideoId=" + workoutVideoId + "}";
    }
}
