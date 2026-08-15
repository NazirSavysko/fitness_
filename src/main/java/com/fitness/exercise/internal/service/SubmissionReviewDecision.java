package com.fitness.exercise.internal.service;

import java.util.Objects;

public sealed interface SubmissionReviewDecision permits SubmissionReviewDecision.Accepted,
        SubmissionReviewDecision.Rejected {

    record Accepted() implements SubmissionReviewDecision {
    }

    record Rejected(String reason) implements SubmissionReviewDecision {
        public Rejected {
            Objects.requireNonNull(reason, "reason");
            reason = reason.trim();
            if (reason.isEmpty() || reason.length() > 1000) {
                throw new IllegalArgumentException("Rejection reason must contain between 1 and 1000 characters");
            }
        }
    }
}
