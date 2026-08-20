package com.fitness.admin.internal.service;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** How the log is filtered (docs/13 §13.3): by administrator, by action, by date, by subject. */
public record AdminAuditQuery(
        @Nullable UUID adminUserId,
        @Nullable String action,
        @Nullable UUID targetId,
        @Nullable Instant from,
        @Nullable Instant to
) {
}
