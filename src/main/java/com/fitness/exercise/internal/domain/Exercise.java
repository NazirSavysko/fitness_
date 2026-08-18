package com.fitness.exercise.internal.domain;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.MeasurementType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@Table(schema = "exercise_data", name = "exercise")
public class Exercise {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Nullable
    @Column(name = "external_id", length = 160, unique = true, updatable = false)
    private String externalId;

    @Column(name = "base_language", nullable = false, length = 35)
    private String baseLanguage;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Nullable
    @Column(name = "description", length = 4000)
    private String description;

    @Nullable
    @Column(name = "common_mistakes", length = 2000)
    private String commonMistakes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "primary_muscle_id", nullable = false)
    private MuscleGroup primaryMuscle;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", length = 20)
    private MovementType movementType;

    @Enumerated(EnumType.STRING)
    @Column(name = "measurement_type", nullable = false, length = 20)
    private MeasurementType measurementType;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "character", length = 20)
    private ExerciseCharacter character;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty", length = 20)
    private Difficulty difficulty;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "laterality", length = 20)
    private Laterality laterality;

    @Nullable
    @Column(name = "image_media_id")
    private UUID imageMediaId;

    @Column(name = "is_custom", nullable = false, updatable = false)
    private boolean custom;

    @Nullable
    @Column(name = "owner_user_id", updatable = false)
    private UUID ownerUserId;

    @Column(name = "is_hidden", nullable = false)
    private boolean hidden;

    @Column(name = "author_deleted", nullable = false)
    private boolean authorDeleted;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @ManyToMany
    @JoinTable(
            schema = "exercise_data",
            name = "exercise_secondary_muscle",
            joinColumns = @JoinColumn(name = "exercise_id"),
            inverseJoinColumns = @JoinColumn(name = "muscle_group_id")
    )
    private Set<MuscleGroup> secondaryMuscles = new LinkedHashSet<>();

    @Getter(AccessLevel.NONE)
    @ManyToMany
    @JoinTable(
            schema = "exercise_data",
            name = "exercise_equipment",
            joinColumns = @JoinColumn(name = "exercise_id"),
            inverseJoinColumns = @JoinColumn(name = "equipment_id")
    )
    private Set<Equipment> equipment = new LinkedHashSet<>();

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<ExerciseVideoLink> videoLinks = new ArrayList<>();

    @Getter(AccessLevel.NONE)
    @ManyToMany
    @JoinTable(
            schema = "exercise_data",
            name = "exercise_alternative",
            joinColumns = @JoinColumn(name = "exercise_id"),
            inverseJoinColumns = @JoinColumn(name = "alternative_exercise_id")
    )
    @OrderColumn(name = "order_index")
    private List<Exercise> alternatives = new ArrayList<>();

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExerciseTranslation> translations = new ArrayList<>();

    protected Exercise() {
    }

    private Exercise(
            UUID id,
            @Nullable String externalId,
            String baseLanguage,
            ExerciseName name,
            MuscleGroup primaryMuscle,
            MeasurementType measurementType,
            boolean custom,
            @Nullable UUID ownerUserId,
            Instant now
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.externalId = normalizeExternalId(externalId);
        this.baseLanguage = ExerciseTranslationId.normalizeLanguage(baseLanguage);
        this.name = Objects.requireNonNull(name, "name").value();
        this.primaryMuscle = Objects.requireNonNull(primaryMuscle, "primaryMuscle");
        this.measurementType = Objects.requireNonNull(measurementType, "measurementType");
        if (custom != (ownerUserId != null)) {
            throw new IllegalArgumentException("A personal exercise must have exactly one owner; a common exercise has none");
        }
        this.custom = custom;
        this.ownerUserId = ownerUserId;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    public static Exercise personal(
            UUID id,
            UUID ownerUserId,
            String baseLanguage,
            ExerciseName name,
            MuscleGroup primaryMuscle,
            MeasurementType measurementType,
            Instant now
    ) {
        return new Exercise(id, null, baseLanguage, name, primaryMuscle, measurementType, true,
                Objects.requireNonNull(ownerUserId, "ownerUserId"), now);
    }

    public static Exercise common(
            UUID id,
            @Nullable String externalId,
            String baseLanguage,
            ExerciseName name,
            MuscleGroup primaryMuscle,
            MeasurementType measurementType,
            Instant now
    ) {
        return new Exercise(id, externalId, baseLanguage, name, primaryMuscle, measurementType, false, null, now);
    }

    public void reviseContent(
            ExerciseName name,
            @Nullable String description,
            @Nullable String commonMistakes,
            @Nullable UUID imageMediaId,
            Instant now
    ) {
        this.name = Objects.requireNonNull(name, "name").value();
        this.description = DomainText.optional(description, 4000, "description");
        this.commonMistakes = DomainText.optional(commonMistakes, 2000, "commonMistakes");
        this.imageMediaId = imageMediaId;
        touch(now);
    }

    public void reviseClassification(
            MuscleGroup primaryMuscle,
            MeasurementType newMeasurementType,
            @Nullable MovementType movementType,
            @Nullable ExerciseCharacter character,
            @Nullable Difficulty difficulty,
            @Nullable Laterality laterality,
            boolean alreadyUsed,
            Instant now
    ) {
        Objects.requireNonNull(primaryMuscle, "primaryMuscle");
        Objects.requireNonNull(newMeasurementType, "newMeasurementType");
        if (alreadyUsed && measurementType != newMeasurementType) {
            throw new IllegalStateException("Measurement type cannot change after the exercise has been used");
        }
        this.primaryMuscle = primaryMuscle;
        this.measurementType = newMeasurementType;
        this.movementType = movementType;
        this.character = character;
        this.difficulty = difficulty;
        this.laterality = laterality;
        touch(now);
    }

    public void replaceEquipment(Collection<Equipment> values, Instant now) {
        LinkedHashSet<Equipment> replacement = new LinkedHashSet<>(Objects.requireNonNull(values, "values"));
        if (replacement.isEmpty()) {
            throw new IllegalArgumentException("At least one equipment value is required");
        }
        equipment.clear();
        equipment.addAll(replacement);
        touch(now);
    }

    public void replaceSecondaryMuscles(Collection<MuscleGroup> values, Instant now) {
        LinkedHashSet<MuscleGroup> replacement = new LinkedHashSet<>(Objects.requireNonNull(values, "values"));
        replacement.remove(primaryMuscle);
        secondaryMuscles.clear();
        secondaryMuscles.addAll(replacement);
        touch(now);
    }

    public void replaceVideos(Collection<ExerciseVideoLink> values, Instant now) {
        List<ExerciseVideoLink> replacement = List.copyOf(Objects.requireNonNull(values, "values"));
        if (replacement.size() > 3) {
            throw new IllegalArgumentException("An exercise may contain at most three video links");
        }
        videoLinks.clear();
        for (ExerciseVideoLink video : replacement) {
            video.attachTo(this);
            videoLinks.add(video);
        }
        touch(now);
    }

    public void replaceAlternatives(Collection<Exercise> values, Instant now) {
        List<Exercise> replacement = List.copyOf(Objects.requireNonNull(values, "values"));
        if (replacement.size() > 5) {
            throw new IllegalArgumentException("An exercise may contain at most five alternatives");
        }
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        for (Exercise alternative : replacement) {
            UUID alternativeId = Objects.requireNonNull(alternative, "alternative").getId();
            if (id.equals(alternativeId)) {
                throw new IllegalArgumentException("An exercise cannot be its own alternative");
            }
            if (!ids.add(alternativeId)) {
                throw new IllegalArgumentException("Alternative exercises must be unique");
            }
        }
        alternatives.clear();
        alternatives.addAll(replacement);
        touch(now);
    }

    public void upsertTranslation(
            String languageTag,
            String translatedName,
            @Nullable String translatedDescription,
            @Nullable String translatedMistakes,
            Instant now
    ) {
        String normalizedLanguage = ExerciseTranslationId.normalizeLanguage(languageTag);
        translations.stream()
                .filter(translation -> translation.languageTag().equalsIgnoreCase(normalizedLanguage))
                .findFirst()
                .ifPresentOrElse(
                        translation -> translation.revise(
                                translatedName, translatedDescription, translatedMistakes, now),
                        () -> translations.add(new ExerciseTranslation(
                                this, normalizedLanguage, translatedName,
                                translatedDescription, translatedMistakes, now))
                );
        touch(now);
    }

    public void hide(Instant now) {
        if (hidden) {
            throw new IllegalStateException("Exercise is already hidden");
        }
        hidden = true;
        touch(now);
    }

    public void restore(Instant now) {
        if (!hidden) {
            throw new IllegalStateException("Exercise is not hidden");
        }
        hidden = false;
        touch(now);
    }

    /**
     * docs/21 §21.1: the author's account was erased, but this exercise is used in somebody else's
     * programme or history, so it survives with a mark rather than being deleted.
     *
     * <p>It is hidden at the same time, which is exactly the behaviour docs/04 §4.7 defines for a
     * hidden exercise: gone from search and from the builder, still fully readable everywhere it is
     * already used. Nobody's training history loses a row because its author closed their account.
     */
    public void markAuthorDeleted(Instant now) {
        if (authorDeleted) {
            return;
        }
        authorDeleted = true;
        hidden = true;
        touch(now);
    }

    public void requireOwnedBy(UUID userId) {
        if (!custom || !Objects.equals(ownerUserId, Objects.requireNonNull(userId, "userId"))) {
            throw new IllegalStateException("Exercise is not owned by this user");
        }
    }

    public void requireCommon() {
        if (custom) {
            throw new IllegalStateException("A common exercise is required");
        }
    }

    public void requireDeletable(boolean alreadyUsed) {
        if (alreadyUsed) {
            throw new IllegalStateException("A used exercise cannot be physically deleted");
        }
    }

    public Exercise copyAsCommon(UUID newId, Instant now) {
        Exercise copy = Exercise.common(
                newId, null, baseLanguage, new ExerciseName(name), primaryMuscle, measurementType, now);
        copy.reviseContent(new ExerciseName(name), description, commonMistakes, imageMediaId, now);
        copy.reviseClassification(
                primaryMuscle, measurementType, movementType, character, difficulty, laterality, false, now);
        copy.replaceEquipment(equipment, now);
        copy.replaceSecondaryMuscles(secondaryMuscles, now);
        List<ExerciseVideoLink> copiedVideos = new ArrayList<>(videoLinks.size());
        for (int orderIndex = 0; orderIndex < videoLinks.size(); orderIndex++) {
            copiedVideos.add(videoLinks.get(orderIndex).copy(orderIndex));
        }
        copy.replaceVideos(copiedVideos, now);
        copy.replaceAlternatives(alternatives, now);
        for (ExerciseTranslation translation : translations) {
            copy.upsertTranslation(
                    translation.languageTag(), translation.getName(), translation.getDescription(),
                    translation.getCommonMistakes(), now);
        }
        return copy;
    }

    public Set<MuscleGroup> secondaryMuscles() {
        return Collections.unmodifiableSet(secondaryMuscles);
    }

    public Set<Equipment> equipment() {
        return Collections.unmodifiableSet(equipment);
    }

    public List<ExerciseVideoLink> videoLinks() {
        return Collections.unmodifiableList(videoLinks);
    }

    public List<Exercise> alternatives() {
        return Collections.unmodifiableList(alternatives);
    }

    public List<ExerciseTranslation> translations() {
        return Collections.unmodifiableList(translations);
    }

    public long version() {
        return version == null ? 0L : version;
    }

    private void touch(Instant now) {
        Instant candidate = Objects.requireNonNull(now, "now");
        updatedAt = candidate.isBefore(createdAt) ? createdAt : candidate;
    }

    private static @Nullable String normalizeExternalId(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim();
        if (candidate.isEmpty() || candidate.length() > 160) {
            throw new IllegalArgumentException("externalId is invalid");
        }
        return candidate;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Exercise exercise && id != null && id.equals(exercise.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Exercise{id=" + id + ", custom=" + custom + ", hidden=" + hidden + "}";
    }
}
