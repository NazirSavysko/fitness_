package com.fitness.workout.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A video attached to one recorded set. docs/11 §11.2: a video is never a standalone object and
 * there is no gallery — the only route to it is opening the session and finding the set.
 *
 * <p>Only the file identifier is kept. The bytes live in storage and the link is issued fresh and
 * short-lived every time (docs/11 §11.4).
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_video")
public class WorkoutVideo {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_set_id", nullable = false)
    private WorkoutSet set;

    @Column(name = "media_file_id", nullable = false, updatable = false)
    private UUID mediaFileId;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Nullable
    @Column(name = "uploaded_at")
    private Instant uploadedAt;

    protected WorkoutVideo() {
    }

    WorkoutVideo(UUID id, WorkoutSet set, UUID mediaFileId, Instant requestedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.set = Objects.requireNonNull(set, "set");
        this.mediaFileId = Objects.requireNonNull(mediaFileId, "mediaFileId");
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
    }

    public void confirmUploaded(Instant now) {
        if (uploadedAt != null) {
            throw new IllegalStateException("This video was already confirmed");
        }
        uploadedAt = now.isBefore(requestedAt) ? requestedAt : now;
    }

    public boolean uploaded() {
        return uploadedAt != null;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof WorkoutVideo video && id != null && id.equals(video.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutVideo{id=" + id + ", uploaded=" + uploaded() + "}";
    }
}
