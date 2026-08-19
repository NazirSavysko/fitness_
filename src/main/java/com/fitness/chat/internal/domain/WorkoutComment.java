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
 * A trainer's comment on one recorded session (docs/10 §10.1).
 *
 * <p>It lives here rather than in {@code workout} for the reason docs/20 §20.3 gives: a comment is
 * communication, and {@code workout} must not learn that communication exists. The session is
 * referenced by identifier only.
 *
 * <p><strong>It outlives the collaboration.</strong> docs/09 §9.3 takes the trainer's access away
 * the moment the relationship ends, but the advice stays with the client — losing months of
 * coaching notes because a collaboration ended would be the client's loss, not the trainer's.
 */
@Getter
@Entity
@Table(schema = "chat_data", name = "workout_comment")
public class WorkoutComment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "workout_session_id", nullable = false, updatable = false)
    private UUID workoutSessionId;

    /** Kept so the counts endpoint can filter without asking another module whose session it was. */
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

    protected WorkoutComment() {
    }

    public WorkoutComment(
            UUID workoutSessionId, UUID clientUserId, UUID trainerUserId, String body, Instant now) {
        this.id = UUID.randomUUID();
        this.workoutSessionId = Objects.requireNonNull(workoutSessionId, "workoutSessionId");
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
                || other instanceof WorkoutComment comment && id != null && id.equals(comment.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutComment{id=" + id + ", workoutSessionId=" + workoutSessionId + "}";
    }
}
