package com.fitness.plan.internal.domain;

/**
 * docs/14 §14.3. Only the transitions listed there exist; anything else is rejected by
 * {@link #requireTransitionTo(PlanStatus)}.
 */
public enum PlanStatus {
    DRAFT,
    ACTIVE,
    INACTIVE,
    ARCHIVED;

    public boolean canTransitionTo(PlanStatus target) {
        return switch (this) {
            case DRAFT -> target == ACTIVE || target == ARCHIVED;
            case ACTIVE -> target == INACTIVE || target == ARCHIVED;
            case INACTIVE -> target == ACTIVE || target == ARCHIVED;
            case ARCHIVED -> target == INACTIVE;
        };
    }

    public void requireTransitionTo(PlanStatus target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStateException("A plan cannot move from " + this + " to " + target);
        }
    }

    public boolean readOnly() {
        return this == ARCHIVED;
    }
}
