package com.fitness.exercise.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class ExerciseFavoriteId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false)
    private UUID exerciseId;

    protected ExerciseFavoriteId() {
    }

    public ExerciseFavoriteId(UUID userId, UUID exerciseId) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.exerciseId = Objects.requireNonNull(exerciseId, "exerciseId");
    }

    public UUID userId() {
        return userId;
    }

    public UUID exerciseId() {
        return exerciseId;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ExerciseFavoriteId id
                && userId.equals(id.userId) && exerciseId.equals(id.exerciseId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, exerciseId);
    }
}
