package com.fitness.exercise.internal.service;

import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.PreconditionFailedException;

final class ExerciseVersionChecks {

    private ExerciseVersionChecks() {
    }

    static void require(long actual, long expected) {
        if (expected < 0 || actual != expected) {
            throw new PreconditionFailedException(
                    ErrorCode.STALE_RESOURCE_VERSION,
                    "The resource was changed by another request"
            );
        }
    }
}
