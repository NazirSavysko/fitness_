package com.fitness.exercise.internal.domain;

import com.fitness.exercise.internal.video.VideoProvider;
import com.fitness.exercise.internal.video.VideoReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@Table(schema = "exercise_data", name = "exercise_video_link")
public class ExerciseVideoLink {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @Column(name = "original_url", nullable = false, length = 2048)
    private String originalUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 16)
    private VideoProvider provider;

    @Column(name = "video_key", nullable = false, length = 160)
    private String videoKey;

    @Nullable
    @Column(name = "start_seconds")
    private Integer startSeconds;

    @Nullable
    @Column(name = "title", length = 120)
    private String title;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    protected ExerciseVideoLink() {
    }

    public ExerciseVideoLink(
            UUID id,
            String originalUrl,
            VideoReference reference,
            @Nullable String title,
            int orderIndex
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.originalUrl = requireUrl(originalUrl);
        VideoReference safeReference = Objects.requireNonNull(reference, "reference");
        this.provider = safeReference.provider();
        this.videoKey = safeReference.key();
        this.startSeconds = safeReference.startSeconds();
        this.title = DomainText.optional(title, 120, "video title");
        if (orderIndex < 0 || orderIndex > 2) {
            throw new IllegalArgumentException("Video order must be between 0 and 2");
        }
        this.orderIndex = orderIndex;
    }

    void attachTo(Exercise exercise) {
        if (this.exercise != null && this.exercise != exercise) {
            throw new IllegalStateException("Video link already belongs to another exercise");
        }
        this.exercise = Objects.requireNonNull(exercise, "exercise");
    }

    ExerciseVideoLink copy(int newOrder) {
        return new ExerciseVideoLink(
                UUID.randomUUID(),
                originalUrl,
                new VideoReference(provider, videoKey, startSeconds),
                title,
                newOrder
        );
    }

    private static String requireUrl(String value) {
        String candidate = Objects.requireNonNull(value, "originalUrl").trim();
        if (candidate.isEmpty() || candidate.length() > 2048) {
            throw new IllegalArgumentException("Video URL is invalid");
        }
        return candidate;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ExerciseVideoLink link && id != null && id.equals(link.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ExerciseVideoLink{id=" + id + ", provider=" + provider + ", videoKey='" + videoKey + "'}";
    }
}
