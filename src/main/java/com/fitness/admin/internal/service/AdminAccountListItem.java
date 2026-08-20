package com.fitness.admin.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One row of the account list.
 *
 * <p>Built for administration and never borrowed from another module. docs/53 §9 is blunt about why:
 * reusing somebody else's response record is exactly how content leaks in — the record grows a field
 * for its own screen and this one starts returning it.
 */
public record AdminAccountListItem(
        UUID id,
        String email,
        @Nullable String displayName,
        boolean emailVerified,
        Set<ApplicationRole> roles,
        AccountState status,
        Instant registeredAt,
        @Nullable Instant lastLoginAt
) {
}
