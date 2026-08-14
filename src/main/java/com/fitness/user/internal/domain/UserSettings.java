package com.fitness.user.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Entity
@Table(schema = "user_data", name = "user_settings")
public class UserSettings {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "language", nullable = false, length = 35)
    private String language;

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(name = "weight_unit", nullable = false, length = 8)
    private WeightUnit weightUnit;

    @Enumerated(EnumType.STRING)
    @Column(name = "length_unit", nullable = false, length = 8)
    private LengthUnit lengthUnit;

    @Column(name = "rest_timer_sound", nullable = false)
    private boolean restTimerSound;

    @Column(name = "rest_timer_vibrate", nullable = false)
    private boolean restTimerVibrate;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected UserSettings() {
    }

    public UserSettings(UUID userId, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.language = "en";
        this.timezone = "UTC";
        this.weightUnit = WeightUnit.KG;
        this.lengthUnit = LengthUnit.CM;
        this.restTimerSound = true;
        this.restTimerVibrate = true;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void update(
            String language,
            String timezone,
            WeightUnit weightUnit,
            LengthUnit lengthUnit,
            boolean restTimerSound,
            boolean restTimerVibrate,
            Instant now
    ) {
        this.language = Objects.requireNonNull(language, "language");
        this.timezone = Objects.requireNonNull(timezone, "timezone");
        this.weightUnit = Objects.requireNonNull(weightUnit, "weightUnit");
        this.lengthUnit = Objects.requireNonNull(lengthUnit, "lengthUnit");
        this.restTimerSound = restTimerSound;
        this.restTimerVibrate = restTimerVibrate;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public UUID userId() {
        return userId;
    }

    public String language() {
        return language;
    }

    public String timezone() {
        return timezone;
    }

    public WeightUnit weightUnit() {
        return weightUnit;
    }

    public LengthUnit lengthUnit() {
        return lengthUnit;
    }

    public boolean restTimerSound() {
        return restTimerSound;
    }

    public boolean restTimerVibrate() {
        return restTimerVibrate;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version == null ? 0L : version;
    }
}
