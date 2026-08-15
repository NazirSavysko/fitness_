package com.fitness.plan.internal.domain;

/**
 * Why a switch between simple and detailed mode succeeded or failed.
 *
 * <p>{@link SetsDiffer} exists so that the client can turn a refusal into a specific warning about
 * losing the differences rather than a generic validation error. The differences are never
 * discarded silently.
 */
public sealed interface ModeSwitchOutcome {

    record SwitchedToDetailed(int generatedSets) implements ModeSwitchOutcome {
    }

    record SwitchedToSimple() implements ModeSwitchOutcome {
    }

    record AlreadyInRequestedMode(boolean detailed) implements ModeSwitchOutcome {
    }

    /** Detailed sets are not all identical, so collapsing them into one set of parameters would lose data. */
    record SetsDiffer(int firstDifferingSetIndex) implements ModeSwitchOutcome {
    }

    /**
     * The sets are identical to one another but simple mode cannot reproduce them — a warm-up set,
     * a multi-step technique, or a technique on every set rather than on the last one. Rejected for
     * the same reason as {@link SetsDiffer}: the difference must not disappear quietly.
     */
    record NotExpressibleInSimpleMode(String reason) implements ModeSwitchOutcome {
    }
}
