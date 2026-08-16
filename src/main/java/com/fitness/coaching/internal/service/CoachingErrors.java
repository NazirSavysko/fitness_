package com.fitness.coaching.internal.service;

import com.fitness.coaching.internal.domain.TransitionOutcome;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;

/** Turns a typed transition refusal into the error the client sees, matched exhaustively. */
final class CoachingErrors {

    private CoachingErrors() {
    }

    /**
     * A relationship somebody is not party to is reported as missing rather than forbidden, so an
     * identifier cannot be probed to learn who trains with whom.
     */
    static NotFoundException notFound() {
        return new NotFoundException(
                ErrorCode.COACHING_RELATION_NOT_FOUND, "The relationship was not found");
    }

    static void require(TransitionOutcome outcome) {
        switch (outcome) {
            case TransitionOutcome.Applied ignored -> {
                // Nothing to report: the transition happened.
            }
            case TransitionOutcome.NotAllowedFrom(var status) -> throw new ConflictException(
                    ErrorCode.COACHING_INVALID_TRANSITION,
                    "A relationship in state " + status + " does not allow that");
            // Reported as missing for the same reason as above: the caller learns nothing.
            case TransitionOutcome.NotYourMove ignored -> throw notFound();
        }
    }
}
