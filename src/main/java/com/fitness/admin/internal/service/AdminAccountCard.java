package com.fitness.admin.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The account card of docs/13 §13.1: name, address, roles, status, when they registered, when they
 * last signed in, and <strong>counts</strong>.
 *
 * <p>Counts, not content. {@code workoutCount} is how many sessions they have recorded and there is
 * no field here that could say what was in one; {@code clientCount} is how many people a trainer
 * works with and {@code hasTrainer} whether somebody has one. docs/13 §13.2 puts fitness data,
 * programmes, messages, videos and personal exercises out of an administrator's reach, and the
 * safest way to honour that is a record with nowhere to put them.
 */
public record AdminAccountCard(
        UUID id,
        String email,
        @Nullable String displayName,
        boolean emailVerified,
        Set<ApplicationRole> roles,
        AccountState status,
        @Nullable String blockedReason,
        Instant registeredAt,
        @Nullable Instant lastLoginAt,
        long workoutCount,
        long clientCount,
        boolean hasTrainer
) {
}
