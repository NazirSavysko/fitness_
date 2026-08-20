package com.fitness.admin.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The filters of docs/13 §13.1 as the endpoint receives them.
 *
 * <p>Separate from {@code AccountQuery} in {@code auth} on purpose: {@code search} here is a free
 * text that may match an address or a name, and turning it into the two things {@code auth}
 * understands — an address fragment and a set of identifiers — is this module's job, because it is
 * the only one allowed to ask both modules.
 */
public record AdminAccountQuery(
        @Nullable String search,
        @Nullable ApplicationRole role,
        @Nullable AccountState status,
        @Nullable Instant registeredFrom,
        @Nullable Instant registeredTo,
        @Nullable Instant activeSince
) {
}
