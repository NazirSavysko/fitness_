package com.fitness.user.api;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record UserSummary(
        UUID id,
        @Nullable String displayName,
        @Nullable UUID photoMediaId
) {
}
