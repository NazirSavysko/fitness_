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
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@Table(schema = "exercise_data", name = "exercise_translation")
public class ExerciseTranslation {

    @EmbeddedId
    private ExerciseTranslationId id;

    @MapsId("exerciseId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Nullable
    @Column(name = "description", length = 4000)
    private String description;

    @Nullable
    @Column(name = "common_mistakes", length = 2000)
    private String commonMistakes;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExerciseTranslation() {
    }

    public ExerciseTranslation(
            Exercise exercise,
            String languageTag,
            String name,
            @Nullable String description,
            @Nullable String commonMistakes,
            Instant now
    ) {
        this.exercise = Objects.requireNonNull(exercise, "exercise");
        this.id = new ExerciseTranslationId(exercise.getId(), languageTag);
        revise(name, description, commonMistakes, now);
    }

    public void revise(
            String name,
            @Nullable String description,
            @Nullable String commonMistakes,
            Instant now
    ) {
        this.name = new ExerciseName(name).value();
        this.description = DomainText.optional(description, 4000, "description");
        this.commonMistakes = DomainText.optional(commonMistakes, 2000, "commonMistakes");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public String languageTag() {
        return id.languageTag();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ExerciseTranslation translation
                && id != null && id.equals(translation.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ExerciseTranslation{id=" + id + "}";
    }
}
