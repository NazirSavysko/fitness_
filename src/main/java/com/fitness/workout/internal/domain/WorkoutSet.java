package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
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
import java.time.Instant;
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
 * One recorded set. A dropset or a rest-pause is one of these with several steps, never several
 * sets (docs/06 §6.4, docs/31 item 28).
 *
 * <p>{@code plannedWeightKg} and {@code plannedReps} are copies taken from the plan at start, so
 * that "planned 3×10×80, actually 3×9×80" stays readable years later even after the programme has
 * been rewritten.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_set")
public class WorkoutSet {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_exercise_id", nullable = false)
    private WorkoutExercise exercise;

    @Column(name = "set_number", nullable = false)
    private int setNumber;

    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 16)
    private SetPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(name = "technique", nullable = false, length = 16)
    private SetTechnique technique;

    @Column(name = "to_failure", nullable = false)
    private boolean toFailure;

    @Column(name = "forced_reps", nullable = false)
    private boolean forcedReps;

    @Column(name = "cheating", nullable = false)
    private boolean cheating;

    @Nullable
    @Column(name = "rpe", precision = 3, scale = 1)
    private BigDecimal rpe;

    @Nullable
    @Column(name = "completed_at")
    private Instant completedAt;

    @Nullable
    @Column(name = "rest_taken_sec")
    private Integer restTakenSec;

    @Nullable
    @Column(name = "planned_weight_kg", precision = 6, scale = 2)
    private BigDecimal plannedWeightKg;

    @Nullable
    @Column(name = "planned_reps")
    private Integer plannedReps;

    @Nullable
    @Column(name = "tonnage_kg", precision = 10, scale = 2)
    private BigDecimal tonnageKg;

    @Nullable
    @Column(name = "total_reps")
    private Integer totalReps;

    /** docs/08 §8.4: {@code weight × (1 + reps / 30)}, from the first step of the set alone. */
    @Nullable
    @Column(name = "estimated_1rm", precision = 6, scale = 1)
    private BigDecimal estimatedOneRepMax;

    /** Null, never zero, when there is nothing in this exercise to compare the set against. */
    @Nullable
    @Column(name = "fatigue_pct", precision = 5, scale = 2)
    private BigDecimal fatiguePct;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "set", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stepNumber ASC")
    private List<WorkoutSetStep> steps = new ArrayList<>();

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "set", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("requestedAt ASC")
    private List<WorkoutVideo> videos = new ArrayList<>();

    protected WorkoutSet() {
    }

    private WorkoutSet(UUID id, WorkoutExercise exercise, int setNumber, RecordedSet recorded) {
        this.id = Objects.requireNonNull(id, "id");
        this.exercise = Objects.requireNonNull(exercise, "exercise");
        this.setNumber = WorkoutNumbers.required(
                setNumber, WorkoutLimits.MIN_SET_NUMBER, WorkoutLimits.MAX_SETS_PER_EXERCISE, "setNumber");
        this.roundNumber = recorded.roundNumber();
        this.purpose = recorded.purpose();
        this.technique = recorded.technique();
        this.toFailure = recorded.toFailure();
        this.forcedReps = recorded.forcedReps();
        this.cheating = recorded.cheating();
        this.rpe = recorded.rpe();
        this.completedAt = recorded.completedAt();
        this.restTakenSec = recorded.restTakenSec();
        this.plannedWeightKg = recorded.plannedWeightKg();
        this.plannedReps = recorded.plannedReps();
    }

    static WorkoutSet record(
            UUID id,
            WorkoutExercise exercise,
            int setNumber,
            RecordedSet recorded,
            Supplier<UUID> identifiers
    ) {
        WorkoutSet set = new WorkoutSet(id, exercise, setNumber, recorded);
        List<RecordedStep> recordedSteps = recorded.steps();
        for (int index = 0; index < recordedSteps.size(); index++) {
            set.steps.add(new WorkoutSetStep(
                    identifiers.get(), set, index + WorkoutLimits.MIN_STEPS, recordedSteps.get(index)));
        }
        return set;
    }

    /** What the calculator needs from this set: the numbers, and nothing that identifies it. */
    com.fitness.workout.internal.metrics.MetricInputs.Set toMetricInput() {
        List<com.fitness.workout.internal.metrics.MetricInputs.Step> inputs =
                new ArrayList<>(steps.size());
        for (WorkoutSetStep step : steps) {
            inputs.add(new com.fitness.workout.internal.metrics.MetricInputs.Step(
                    step.getWeightKg(), step.getReps(), step.getDurationSec(), step.getDistanceM()));
        }
        return new com.fitness.workout.internal.metrics.MetricInputs.Set(purpose, inputs);
    }

    /** docs/08 §8.6: computed once, when the session is put away, and never recomputed on read. */
    void applyMetrics(com.fitness.workout.internal.metrics.SetMetrics metrics) {
        this.tonnageKg = metrics.tonnageKg();
        this.totalReps = metrics.totalReps();
        this.estimatedOneRepMax = metrics.estimatedStrength();
        this.fatiguePct = metrics.fatiguePct();
    }

    public WorkoutVideo attachVideo(UUID id, UUID mediaFileId, Instant requestedAt) {
        WorkoutVideo video = new WorkoutVideo(id, this, mediaFileId, requestedAt);
        videos.add(video);
        return video;
    }

    public RecordedSet toRecorded() {
        return new RecordedSet(
                roundNumber, purpose, technique, toFailure, forcedReps, cheating, rpe, completedAt,
                restTakenSec, plannedWeightKg, plannedReps,
                steps.stream().map(WorkoutSetStep::toRecorded).toList());
    }

    public boolean working() {
        return purpose == SetPurpose.WORKING;
    }

    /** Whether this set was actually performed, as opposed to merely copied from the plan. */
    public boolean performed() {
        return !steps.isEmpty();
    }

    public List<WorkoutSetStep> steps() {
        return Collections.unmodifiableList(steps);
    }

    public List<WorkoutVideo> videos() {
        return Collections.unmodifiableList(videos);
    }

    public long uploadedVideoCount() {
        return videos.stream().filter(WorkoutVideo::uploaded).count();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof WorkoutSet set && id != null && id.equals(set.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutSet{id=" + id + ", setNumber=" + setNumber + ", technique=" + technique + "}";
    }
}
