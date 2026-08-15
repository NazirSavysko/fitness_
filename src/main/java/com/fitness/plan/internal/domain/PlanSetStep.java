package com.fitness.plan.internal.domain;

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
 * One step of a planned set. Weight and repetitions exist here and nowhere else in the module
 * (docs/06 §6.5, docs/31 item 19), so there is exactly one storage location and one calculation
 * path for them.
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "plan_set_step")
public class PlanSetStep implements OrderedChild {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_set_id", nullable = false)
    private PlanSet set;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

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

    protected PlanSetStep() {
    }

    PlanSetStep(UUID id, PlanSet set, int orderIndex, PlannedStep values) {
        this.id = Objects.requireNonNull(id, "id");
        this.set = Objects.requireNonNull(set, "set");
        this.orderIndex = Ranges.required(orderIndex, 0, PlanLimits.MAX_STEPS - 1, "orderIndex");
        Objects.requireNonNull(values, "values");
        this.weightKg = values.weightKg();
        this.reps = values.reps();
        this.durationSec = values.durationSec();
        this.distanceM = values.distanceM();
    }

    @Override
    public void assignOrderIndex(int orderIndex) {
        this.orderIndex = Ranges.required(orderIndex, 0, PlanLimits.MAX_STEPS - 1, "orderIndex");
    }

    PlannedStep toPlanned() {
        return new PlannedStep(weightKg, reps, durationSec, distanceM);
    }

    PlanSetStep copyFor(PlanSet target, UUID newId) {
        return new PlanSetStep(newId, target, orderIndex, toPlanned());
    }

    boolean hasSameValuesAs(PlanSetStep other) {
        return sameNumber(weightKg, other.weightKg)
                && Objects.equals(reps, other.reps)
                && Objects.equals(durationSec, other.durationSec)
                && sameNumber(distanceM, other.distanceM);
    }

    private static boolean sameNumber(@Nullable BigDecimal left, @Nullable BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlanSetStep step && id != null && id.equals(step.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PlanSetStep{id=" + id + ", orderIndex=" + orderIndex + "}";
    }
}
