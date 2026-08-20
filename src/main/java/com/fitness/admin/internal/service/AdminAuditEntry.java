package com.fitness.admin.internal.service;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One line of the log as it is read back (docs/13 §13.3).
 *
 * <p>Identifiers, an action, a reason and an address. No name is resolved and no target is expanded:
 * an entry about a message says which message, never what it said.
 */
public record AdminAuditEntry(
        UUID id,
        UUID adminUserId,
        String action,
        String targetType,
        @Nullable UUID targetId,
        @Nullable String reason,
        @Nullable String ipAddress,
        Instant createdAt
) {
}
