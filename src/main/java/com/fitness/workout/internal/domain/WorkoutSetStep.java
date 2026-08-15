package com.fitness.workout.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One step of a recorded set. Weight and repetitions live here and nowhere else in the module
 * (docs/06 §6.5, docs/31 item 19), so tonnage has one source and one calculation path.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_set_step")
public class WorkoutSetStep {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_set_id", nullable = false)
    private WorkoutSet set;

    @Column(name = "step_number", nullable = false)
    private int stepNumber;

    @Nullable
    @Column(name = "weight_kg", precision = 6, scale = 2)
    private BigDecimal weightKg;

    @Nullable
    @Column(name = "reps")
    private Integer reps;

    @Nullable
    @Column(name = "duration_sec")
    private Integer durationSec;

    @Nullable
    @Column(name = "distance_m", precision = 8, scale = 2)
    private BigDecimal distanceM;

    protected WorkoutSetStep() {
    }

    WorkoutSetStep(UUID id, WorkoutSet set, int stepNumber, RecordedStep values) {
        this.id = Objects.requireNonNull(id, "id");
        this.set = Objects.requireNonNull(set, "set");
        this.stepNumber = WorkoutNumbers.required(
                stepNumber, WorkoutLimits.MIN_STEPS, WorkoutLimits.MAX_STEPS, "stepNumber");
        this.weightKg = values.weightKg();
        this.reps = values.reps();
        this.durationSec = values.durationSec();
        this.distanceM = values.distanceM();
    }

    public RecordedStep toRecorded() {
        return new RecordedStep(weightKg, reps, durationSec, distanceM);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof WorkoutSetStep step && id != null && id.equals(step.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutSetStep{id=" + id + ", stepNumber=" + stepNumber + "}";
    }
}
