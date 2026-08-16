package com.fitness.coaching.internal.domain;

import com.fitness.coaching.api.RelationStatus;

/**
 * Why a transition attempt succeeded or failed, typed rather than stringly, so the controller maps
 * a type instead of parsing a message.
 */
public sealed interface TransitionOutcome {

    record Applied(RelationStatus status) implements TransitionOutcome {
    }

    /** The transition is not one docs/14 §14.2 allows from the state the relationship is in. */
    record NotAllowedFrom(RelationStatus status) implements TransitionOutcome {
    }

    /** The right transition asked for by the wrong party — only the recipient accepts, only the sender cancels. */
    record NotYourMove(String detail) implements TransitionOutcome {
    }
}
