package com.fitness.user.internal.service;

import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.PreconditionFailedException;

final class VersionChecks {

    private VersionChecks() {
    }

    static void require(long actualVersion, long expectedVersion) {
        if (actualVersion != expectedVersion) {
            throw new PreconditionFailedException(
                    ErrorCode.STALE_RESOURCE_VERSION,
                    "The resource changed after it was read; fetch it again and retry"
            );
        }
    }
}
