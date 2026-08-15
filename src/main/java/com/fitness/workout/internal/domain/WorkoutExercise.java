package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One exercise of a recorded session.
 *
 * <p>{@code exerciseName} and {@code measurementType} are copies, not lookups (docs/23 §23.4).
 * Renaming or hiding the catalogue entry afterwards leaves this row exactly as it was, which is the
 * whole reason the duplication is there.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_exercise")
public class WorkoutExercise {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_block_id", nullable = false)
    private WorkoutBlock block;

    @Column(name = "exercise_id", nullable = false)
    private UUID exerciseId;

    @Column(name = "exercise_name", nullable = false, length = 120)
    private String exerciseName;

    @Enumerated(EnumType.STRING)
    @Column(name = "measurement_type", nullable = false, length = 20)
    private MeasurementType measurementType;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Nullable
    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "skipped", nullable = false)
    private boolean skipped;

    @Nullable
    @Column(name = "tonnage_kg", precision = 10, scale = 2)
    private BigDecimal tonnageKg;

    @Nullable
    @Column(name = "reps")
    private Integer reps;

    @Nullable
    @Column(name = "working_sets")
    private Integer workingSets;

    /** Written by the metrics task; deliberately left null here. */
    @Nullable
    @Column(name = "fatigue_last_pct", precision = 5, scale = 2)
    private BigDecimal fatigueLastPct;

    /** Written by the metrics task; deliberately left null here. */
    @Nullable
    @Column(name = "fatigue_avg_pct", precision = 5, scale = 2)
    private BigDecimal fatigueAvgPct;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("setNumber ASC")
    private List<WorkoutSet> sets = new ArrayList<>();

    protected WorkoutExercise() {
    }

    private WorkoutExercise(
            UUID id, WorkoutBlock block, int orderIndex, RecordedExercise recorded, ExerciseIdentity identity) {
        this.id = Objects.requireNonNull(id, "id");
        this.block = Objects.requireNonNull(block, "block");
        this.exerciseId = recorded.exerciseId();
        this.exerciseName = identity.name();
        this.measurementType = identity.measurementType();
        this.orderIndex = WorkoutNumbers.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
        this.note = recorded.note();
        this.skipped = recorded.skipped();
    }

    static WorkoutExercise record(
            UUID id,
            WorkoutBlock block,
            int orderIndex,
            RecordedExercise recorded,
            ExerciseIdentity identity,
            Supplier<UUID> identifiers
    ) {
        WorkoutExercise exercise = new WorkoutExercise(id, block, orderIndex, recorded, identity);
        List<RecordedSet> recordedSets = recorded.sets();
        for (int index = 0; index < recordedSets.size(); index++) {
            RecordedSet set = recordedSets.get(index);
            set.requireCompatibleWith(identity.measurementType());
            exercise.sets.add(WorkoutSet.record(
                    identifiers.get(), exercise, index + WorkoutLimits.MIN_SET_NUMBER, set, identifiers));
        }
        return exercise;
    }

    /**
     * docs/08 §8.1–8.3. Warm-up sets are excluded from every metric, and a measurement type that
     * has no tonnage leaves the column null rather than zero — a chart has to be able to tell
     * "nothing lifted" from "not applicable".
     */
    void computeMetrics() {
        BigDecimal tonnage = null;
        Integer repetitions = null;
        int working = 0;
        for (WorkoutSet set : sets) {
            set.computeMetrics(measurementType);
            if (!set.working() || !set.performed()) {
                continue;
            }
            working++;
            if (set.getTonnageKg() != null) {
                tonnage = tonnage == null ? set.getTonnageKg() : tonnage.add(set.getTonnageKg());
            }
            if (set.getTotalReps() != null) {
                repetitions = repetitions == null ? set.getTotalReps() : repetitions + set.getTotalReps();
            }
        }
        this.tonnageKg = tonnage;
        this.reps = repetitions;
        this.workingSets = working;
    }

    public List<WorkoutSet> sets() {
        return Collections.unmodifiableList(sets);
    }

    public java.util.Optional<WorkoutSet> set(UUID setId) {
        return sets.stream().filter(set -> set.getId().equals(setId)).findFirst();
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof WorkoutExercise exercise && id != null && id.equals(exercise.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutExercise{id=" + id + ", exerciseId=" + exerciseId + ", name=" + exerciseName + "}";
    }
}
