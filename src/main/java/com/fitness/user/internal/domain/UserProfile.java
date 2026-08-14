package com.fitness.user.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Entity
@Table(schema = "user_data", name = "user_profile")
public class UserProfile {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Nullable
    @Column(name = "first_name", length = 100)
    private String firstName;

    @Nullable
    @Column(name = "last_name", length = 100)
    private String lastName;

    @Nullable
    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 16)
    private Gender gender;

    @Nullable
    @Column(name = "height_cm", precision = 5, scale = 2)
    private BigDecimal heightCm;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 16)
    private ExperienceLevel experienceLevel;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "goal", length = 16)
    private FitnessGoal goal;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "activity_level", length = 16)
    private ActivityLevel activityLevel;

    @Nullable
    @Column(name = "photo_media_id")
    private UUID photoMediaId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected UserProfile() {
    }

    public UserProfile(UUID id, Instant now) {
        this.id = Objects.requireNonNull(id, "id");
        this.gender = Gender.UNSPECIFIED;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    public void updateProfile(
            @Nullable String firstName,
            @Nullable String lastName,
            @Nullable LocalDate birthDate,
            Gender gender,
            @Nullable BigDecimal heightCm,
            @Nullable ExperienceLevel experienceLevel,
            @Nullable FitnessGoal goal,
            @Nullable ActivityLevel activityLevel,
            Instant now
    ) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.birthDate = birthDate;
        this.gender = Objects.requireNonNull(gender, "gender");
        this.heightCm = heightCm;
        this.experienceLevel = experienceLevel;
        this.goal = goal;
        this.activityLevel = activityLevel;
        touch(now);
    }

    public void changePhoto(@Nullable UUID photoMediaId, Instant now) {
        this.photoMediaId = photoMediaId;
        touch(now);
    }

    private void touch(Instant now) {
        Instant candidate = Objects.requireNonNull(now, "now");
        this.updatedAt = candidate.isBefore(createdAt) ? createdAt : candidate;
    }

    public UUID id() {
        return id;
    }

    public @Nullable String firstName() {
        return firstName;
    }

    public @Nullable String lastName() {
        return lastName;
    }

    public @Nullable LocalDate birthDate() {
        return birthDate;
    }

    public Gender gender() {
        return gender;
    }

    public @Nullable BigDecimal heightCm() {
        return heightCm;
    }

    public @Nullable ExperienceLevel experienceLevel() {
        return experienceLevel;
    }

    public @Nullable FitnessGoal goal() {
        return goal;
    }

    public @Nullable ActivityLevel activityLevel() {
        return activityLevel;
    }

    public @Nullable UUID photoMediaId() {
        return photoMediaId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version == null ? 0L : version;
    }
}
