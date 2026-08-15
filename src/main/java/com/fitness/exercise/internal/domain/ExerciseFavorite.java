package com.fitness.exercise.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(schema = "exercise_data", name = "exercise_favorite")
public class ExerciseFavorite {

    @EmbeddedId
    private ExerciseFavoriteId id;

    @MapsId("exerciseId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ExerciseFavorite() {
    }

    public ExerciseFavorite(UUID userId, Exercise exercise, Instant now) {
        this.exercise = Objects.requireNonNull(exercise, "exercise");
        this.id = new ExerciseFavoriteId(userId, exercise.getId());
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ExerciseFavorite favourite
                && id != null && id.equals(favourite.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ExerciseFavorite{id=" + id + "}";
    }
}
