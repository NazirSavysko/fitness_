package com.fitness.plan.internal.domain;

import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * One planned set. A dropset or a rest-pause is one of these with several steps, never several
 * sets (docs/06 §6.4, docs/31 item 28). Rows exist only while the owning exercise is in detailed
 * mode.
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "plan_set")
public class PlanSet implements OrderedChild {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_block_exercise_id", nullable = false)
    private PlanBlockExercise blockExercise;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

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

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "set", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<PlanSetStep> steps = new ArrayList<>();

    protected PlanSet() {
    }

    private PlanSet(UUID id, PlanBlockExercise blockExercise, int orderIndex, PlannedSet planned) {
        this.id = Objects.requireNonNull(id, "id");
        this.blockExercise = Objects.requireNonNull(blockExercise, "blockExercise");
        this.orderIndex = Ranges.required(orderIndex, 0, PlanLimits.MAX_SETS - 1, "orderIndex");
        this.purpose = planned.purpose();
        this.technique = planned.technique();
        this.toFailure = planned.toFailure();
        this.forcedReps = planned.forcedReps();
        this.cheating = planned.cheating();
    }

    static PlanSet from(
            UUID id,
            PlanBlockExercise blockExercise,
            int orderIndex,
            PlannedSet planned,
            Supplier<UUID> identifiers
    ) {
        PlanSet set = new PlanSet(id, blockExercise, orderIndex, planned);
        List<PlannedStep> plannedSteps = planned.steps();
        for (int index = 0; index < plannedSteps.size(); index++) {
            set.steps.add(new PlanSetStep(identifiers.get(), set, index, plannedSteps.get(index)));
        }
        return set;
    }

    public List<PlanSetStep> steps() {
        return Collections.unmodifiableList(steps);
    }

    PlannedSet toPlanned() {
        return new PlannedSet(
                purpose, technique, toFailure, forcedReps, cheating,
                steps.stream().map(PlanSetStep::toPlanned).toList());
    }

    PlanSetSnapshot toSnapshot() {
        List<PlanStepSnapshot> snapshotSteps = new ArrayList<>(steps.size());
        for (int index = 0; index < steps.size(); index++) {
            PlanSetStep step = steps.get(index);
            snapshotSteps.add(new PlanStepSnapshot(
                    index, step.getWeightKg(), step.getReps(), step.getReps(),
                    step.getDurationSec(), step.getDistanceM()));
        }
        return new PlanSetSnapshot(
                orderIndex, purpose, technique, toFailure, forcedReps, cheating, snapshotSteps);
    }

    PlanSet copyFor(PlanBlockExercise target, Supplier<UUID> identifiers) {
        return from(identifiers.get(), target, orderIndex, toPlanned(), identifiers);
    }

    /** Identity for the detailed-to-simple check: everything except the position in the list. */
    boolean hasSameContentAs(PlanSet other) {
        if (purpose != other.purpose
                || technique != other.technique
                || toFailure != other.toFailure
                || forcedReps != other.forcedReps
                || cheating != other.cheating
                || steps.size() != other.steps.size()) {
            return false;
        }
        for (int index = 0; index < steps.size(); index++) {
            if (!steps.get(index).hasSameValuesAs(other.steps.get(index))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void assignOrderIndex(int orderIndex) {
        this.orderIndex = Ranges.required(orderIndex, 0, PlanLimits.MAX_SETS - 1, "orderIndex");
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlanSet set && id != null && id.equals(set.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PlanSet{id=" + id + ", orderIndex=" + orderIndex + ", technique=" + technique + "}";
    }
}
