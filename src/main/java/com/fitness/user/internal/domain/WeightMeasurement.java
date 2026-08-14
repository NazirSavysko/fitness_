package com.fitness.user.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(schema = "user_data", name = "user_weight_measurement")
public class WeightMeasurement {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "weight_kg", nullable = false, precision = 6, scale = 3)
    private BigDecimal weightKg;

    @Column(name = "measured_at", nullable = false, updatable = false)
    private Instant measuredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WeightMeasurement() {
    }

    public WeightMeasurement(UUID userId, BigDecimal weightKg, Instant measuredAt, Instant createdAt) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.weightKg = Objects.requireNonNull(weightKg, "weightKg");
        this.measuredAt = Objects.requireNonNull(measuredAt, "measuredAt");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID id() {
        return id;
    }

    public UUID userId() {
        return userId;
    }

    public BigDecimal weightKg() {
        return weightKg;
    }

    public Instant measuredAt() {
        return measuredAt;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
