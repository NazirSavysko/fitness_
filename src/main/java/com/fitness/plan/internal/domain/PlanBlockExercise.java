package com.fitness.plan.internal.domain;

import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One catalogue exercise inside a block, with its planned parameters.
 *
 * <p>This is where the two ways of specifying sets live (docs/05 §5.6). In simple mode there are no
 * {@code plan_set} rows at all: the number of sets is the block's round count and the parameters
 * are the fields below. In detailed mode the rows exist. Everything that reads sets goes through
 * {@link #effectiveSets(int)}, so no caller above the repository has to know which mode is active.
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "plan_block_exercise")
public class PlanBlockExercise implements OrderedChild {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_block_id", nullable = false)
    private PlanBlock block;

    @Column(name = "exercise_id", nullable = false)
    private UUID exerciseId;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Nullable
    @Column(name = "target_reps_min")
    private Integer targetRepsMin;

    @Nullable
    @Column(name = "target_reps_max")
    private Integer targetRepsMax;

    @Nullable
    @Column(name = "target_weight_kg", precision = 6, scale = 2)
    private BigDecimal targetWeightKg;

    @Nullable
    @Column(name = "target_percent_1rm", precision = 5, scale = 2)
    private BigDecimal targetPercentOfOneRepMax;

    @Nullable
    @Column(name = "target_duration_sec")
    private Integer targetDurationSec;

    @Nullable
    @Column(name = "target_distance_m", precision = 8, scale = 2)
    private BigDecimal targetDistanceM;

    @Nullable
    @Column(name = "tempo", length = 7)
    private String tempo;

    @Nullable
    @Column(name = "rest_sec")
    private Integer restSec;

    @Column(name = "last_set_to_failure", nullable = false)
    private boolean lastSetToFailure;

    @Enumerated(EnumType.STRING)
    @Column(name = "planned_technique", nullable = false, length = 16)
    private SetTechnique plannedTechnique;

    @Nullable
    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "detailed_mode", nullable = false)
    private boolean detailedMode;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "blockExercise", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<PlanSet> sets = new ArrayList<>();

    @Getter(AccessLevel.NONE)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            schema = "plan_data",
            name = "plan_exercise_alternative",
            joinColumns = @JoinColumn(name = "plan_block_exercise_id")
    )
    @Column(name = "exercise_id", nullable = false)
    @OrderColumn(name = "order_index")
    private List<UUID> alternativeExerciseIds = new ArrayList<>();

    protected PlanBlockExercise() {
    }

    PlanBlockExercise(UUID id, PlanBlock block, UUID exerciseId, int orderIndex, ExerciseTargets targets) {
        this.id = Objects.requireNonNull(id, "id");
        this.block = Objects.requireNonNull(block, "block");
        this.exerciseId = Objects.requireNonNull(exerciseId, "exerciseId");
        this.orderIndex = Ranges.required(
                orderIndex, 0, PlanLimits.MAX_EXERCISES_PER_CIRCUIT - 1, "orderIndex");
        applyTargets(targets);
    }

    public void retarget(ExerciseTargets targets) {
        applyTargets(targets);
    }

    /** docs/05 §5.6: replacing the exercise keeps the parameters that were planned for it. */
    public void replaceCatalogueExercise(UUID newExerciseId) {
        this.exerciseId = Objects.requireNonNull(newExerciseId, "newExerciseId");
    }

    public void replaceAlternatives(List<UUID> exerciseIds) {
        LinkedHashSet<UUID> unique = new LinkedHashSet<>(exerciseIds);
        if (unique.size() > PlanLimits.MAX_ALTERNATIVES) {
            throw new IllegalArgumentException(
                    "At most " + PlanLimits.MAX_ALTERNATIVES + " alternatives may be planned");
        }
        if (unique.contains(exerciseId)) {
            throw new IllegalArgumentException("An exercise cannot be its own alternative");
        }
        alternativeExerciseIds.clear();
        alternativeExerciseIds.addAll(unique);
    }

    /**
     * The one read path over sets. In detailed mode it reports the stored rows; in simple mode it
     * expands the parameters into {@code rounds} concrete sets, with the planned technique and the
     * to-failure flag landing on the last one as docs/05 §5.6 describes.
     */
    public List<PlanSetSnapshot> effectiveSets(int rounds) {
        if (detailedMode) {
            List<PlanSetSnapshot> stored = new ArrayList<>(sets.size());
            for (PlanSet set : sets) {
                stored.add(set.toSnapshot());
            }
            return List.copyOf(stored);
        }
        return expandSimpleMode(rounds);
    }

    public ModeSwitchOutcome switchToDetailedMode(int rounds, Supplier<UUID> identifiers) {
        if (detailedMode) {
            return new ModeSwitchOutcome.AlreadyInRequestedMode(true);
        }
        List<PlanSetSnapshot> expanded = expandSimpleMode(rounds);
        sets.clear();
        for (PlanSetSnapshot snapshot : expanded) {
            sets.add(PlanSet.from(
                    identifiers.get(), this, snapshot.orderIndex(), toPlanned(snapshot), identifiers));
        }
        detailedMode = true;
        OrderedChildren.reindex(sets);
        return new ModeSwitchOutcome.SwitchedToDetailed(sets.size());
    }

    public ModeSwitchOutcome switchToSimpleMode() {
        if (!detailedMode) {
            return new ModeSwitchOutcome.AlreadyInRequestedMode(false);
        }
        for (int index = 1; index < sets.size(); index++) {
            if (!sets.getFirst().hasSameContentAs(sets.get(index))) {
                return new ModeSwitchOutcome.SetsDiffer(index);
            }
        }
        if (!sets.isEmpty()) {
            PlanSet common = sets.getFirst();
            String obstacle = simpleModeObstacle(common, sets.size());
            if (obstacle != null) {
                return new ModeSwitchOutcome.NotExpressibleInSimpleMode(obstacle);
            }
            adoptTargetsFrom(common);
        }
        sets.clear();
        detailedMode = false;
        return new ModeSwitchOutcome.SwitchedToSimple();
    }

    /** Replaces the whole set list and puts the exercise into detailed mode. */
    void replaceSets(List<PlannedSet> planned, Supplier<UUID> identifiers) {
        if (planned.size() < PlanLimits.MIN_SETS || planned.size() > PlanLimits.MAX_SETS) {
            throw new IllegalArgumentException(
                    "An exercise has between " + PlanLimits.MIN_SETS + " and " + PlanLimits.MAX_SETS + " sets");
        }
        sets.clear();
        for (int index = 0; index < planned.size(); index++) {
            sets.add(PlanSet.from(identifiers.get(), this, index, planned.get(index), identifiers));
        }
        detailedMode = true;
        OrderedChildren.reindex(sets);
    }

    /**
     * Keeps the stored sets in step with the block's round count, which is what a round means for
     * every exercise of the block (docs/05 §5.5).
     */
    void resizeSets(int rounds, Supplier<UUID> identifiers) {
        if (!detailedMode || sets.size() == rounds) {
            return;
        }
        while (sets.size() > rounds) {
            sets.removeLast();
        }
        while (sets.size() < rounds) {
            PlannedSet template = sets.isEmpty()
                    ? PlannedSet.working(SetTechnique.NORMAL, false, List.of(targetStep()))
                    : sets.getLast().toPlanned();
            sets.add(PlanSet.from(identifiers.get(), this, sets.size(), template, identifiers));
        }
        OrderedChildren.reindex(sets);
    }

    PlanBlockExercise copyFor(PlanBlock target, Supplier<UUID> identifiers) {
        PlanBlockExercise copy = new PlanBlockExercise(
                identifiers.get(), target, exerciseId, orderIndex, targets());
        copy.detailedMode = detailedMode;
        copy.alternativeExerciseIds.addAll(alternativeExerciseIds);
        for (PlanSet set : sets) {
            copy.sets.add(set.copyFor(copy, identifiers));
        }
        OrderedChildren.reindex(copy.sets);
        return copy;
    }

    public List<PlanSet> sets() {
        return Collections.unmodifiableList(sets);
    }

    public List<UUID> alternativeExerciseIds() {
        return Collections.unmodifiableList(alternativeExerciseIds);
    }

    public ExerciseTargets targets() {
        return new ExerciseTargets(
                RepRange.of(targetRepsMin, targetRepsMax),
                targetWeightKg,
                targetPercentOfOneRepMax,
                targetDurationSec,
                targetDistanceM,
                Tempo.parse(tempo),
                restSec,
                lastSetToFailure,
                plannedTechnique,
                note);
    }

    public int effectiveRestSec(int blockRestSec) {
        return restSec == null ? blockRestSec : restSec;
    }

    @Override
    public void assignOrderIndex(int orderIndex) {
        this.orderIndex = Ranges.required(
                orderIndex, 0, PlanLimits.MAX_EXERCISES_PER_CIRCUIT - 1, "orderIndex");
    }

    private void applyTargets(ExerciseTargets targets) {
        Objects.requireNonNull(targets, "targets");
        RepRange reps = targets.reps();
        this.targetRepsMin = reps == null ? null : reps.min();
        this.targetRepsMax = reps == null ? null : reps.max();
        this.targetWeightKg = targets.weightKg();
        this.targetPercentOfOneRepMax = targets.percentOfOneRepMax();
        this.targetDurationSec = targets.durationSec();
        this.targetDistanceM = targets.distanceM();
        Tempo value = targets.tempo();
        this.tempo = value == null ? null : value.value();
        this.restSec = targets.restSec();
        this.lastSetToFailure = targets.lastSetToFailure();
        this.plannedTechnique = targets.plannedTechnique();
        this.note = targets.note();
    }

    private List<PlanSetSnapshot> expandSimpleMode(int rounds) {
        List<PlanStepSnapshot> step = List.of(new PlanStepSnapshot(
                0, targetWeightKg, targetRepsMin, targetRepsMax, targetDurationSec, targetDistanceM));
        List<PlanSetSnapshot> expanded = new ArrayList<>(rounds);
        for (int index = 0; index < rounds; index++) {
            boolean last = index == rounds - 1;
            expanded.add(new PlanSetSnapshot(
                    index,
                    SetPurpose.WORKING,
                    last ? plannedTechnique : SetTechnique.NORMAL,
                    last && lastSetToFailure,
                    false,
                    false,
                    step));
        }
        return List.copyOf(expanded);
    }

    private PlannedStep targetStep() {
        return new PlannedStep(targetWeightKg, targetRepsMax, targetDurationSec, targetDistanceM);
    }

    private static PlannedSet toPlanned(PlanSetSnapshot snapshot) {
        List<PlannedStep> steps = snapshot.steps().stream()
                .map(step -> new PlannedStep(
                        step.weightKg(), step.repsMax(), step.durationSec(), step.distanceM()))
                .toList();
        return new PlannedSet(
                snapshot.purpose(), snapshot.technique(), snapshot.toFailure(),
                snapshot.forcedReps(), snapshot.cheating(), steps);
    }

    private static @Nullable String simpleModeObstacle(PlanSet common, int setCount) {
        if (common.getPurpose() != SetPurpose.WORKING) {
            return "a warm-up set has no place in simple mode";
        }
        if (common.steps().size() > 1) {
            return "a multi-step technique cannot be described by one set of parameters";
        }
        if (common.isForcedReps() || common.isCheating()) {
            return "per-set flags cannot be described by one set of parameters";
        }
        if (setCount > 1 && (common.getTechnique() != SetTechnique.NORMAL || common.isToFailure())) {
            return "simple mode plans a technique for the last set only";
        }
        return null;
    }

    /**
     * Carries the common set's values back into the parameters so that nothing typed in detailed
     * mode is thrown away. A repetition target already covering the planned number is left alone,
     * which makes a range survive the round trip intact.
     */
    private void adoptTargetsFrom(PlanSet common) {
        plannedTechnique = common.getTechnique();
        lastSetToFailure = common.isToFailure();
        if (common.steps().isEmpty()) {
            return;
        }
        PlanSetStep step = common.steps().getFirst();
        if (step.getWeightKg() != null) {
            targetWeightKg = step.getWeightKg();
        }
        if (step.getDurationSec() != null) {
            targetDurationSec = step.getDurationSec();
        }
        if (step.getDistanceM() != null) {
            targetDistanceM = step.getDistanceM();
        }
        Integer reps = step.getReps();
        if (reps != null && !coversReps(reps)) {
            targetRepsMin = reps;
            targetRepsMax = reps;
        }
    }

    private boolean coversReps(int reps) {
        return targetRepsMin != null && targetRepsMax != null
                && reps >= targetRepsMin && reps <= targetRepsMax;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof PlanBlockExercise exercise && id != null && id.equals(exercise.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PlanBlockExercise{id=" + id + ", exerciseId=" + exerciseId
                + ", orderIndex=" + orderIndex + ", detailedMode=" + detailedMode + "}";
    }
}
