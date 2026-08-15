package com.fitness.exercise.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.UUID;

@Embeddable
public class ExerciseTranslationId implements Serializable {

    @Column(name = "exercise_id", nullable = false)
    private UUID exerciseId;

    @Column(name = "language_tag", nullable = false, length = 35)
    private String languageTag;

    protected ExerciseTranslationId() {
    }

    public ExerciseTranslationId(UUID exerciseId, String languageTag) {
        this.exerciseId = Objects.requireNonNull(exerciseId, "exerciseId");
        this.languageTag = normalizeLanguage(languageTag);
    }

    public UUID exerciseId() {
        return exerciseId;
    }

    public String languageTag() {
        return languageTag;
    }

    static String normalizeLanguage(String value) {
        String candidate = Objects.requireNonNull(value, "languageTag").trim();
        if (candidate.isEmpty() || candidate.length() > 35) {
            throw new IllegalArgumentException("Language tag is invalid");
        }
        try {
            String canonical = new Locale.Builder().setLanguageTag(candidate).build().toLanguageTag();
            if (canonical.equals("und")) {
                throw new IllegalArgumentException("Language tag is invalid");
            }
            return canonical;
        } catch (IllformedLocaleException exception) {
            throw new IllegalArgumentException("Language tag is invalid", exception);
        }
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof ExerciseTranslationId id
                && exerciseId.equals(id.exerciseId)
                && languageTag.equals(id.languageTag);
    }

    @Override
    public int hashCode() {
        return Objects.hash(exerciseId, languageTag);
    }
}
