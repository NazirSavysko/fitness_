package com.fitness.auth.api;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The filters of docs/13 §13.1, as one object so the facade does not grow a method per combination.
 *
 * <p>Every field is optional and {@code null} means "do not filter on this".
 *
 * @param emailFragment  a substring of the address, matched case-insensitively
 * @param userIds        accounts to include regardless of the address filter. This is how a search
 *                       by <em>name</em> works without a cross-module query: {@code admin} asks
 *                       {@code user} which people match, and hands the identifiers here. This module
 *                       has never heard of a name and must not start now
 * @param role           only accounts holding this role
 * @param status         only accounts in this state
 * @param registeredFrom registered at or after this moment
 * @param registeredTo   registered at or before this moment
 * @param activeSince    only accounts that have signed in since this moment
 */
public record AccountQuery(
        @Nullable String emailFragment,
        @Nullable Set<UUID> userIds,
        @Nullable ApplicationRole role,
        @Nullable AccountState status,
        @Nullable Instant registeredFrom,
        @Nullable Instant registeredTo,
        @Nullable Instant activeSince
) {

    public AccountQuery {
        emailFragment = emailFragment == null || emailFragment.isBlank() ? null : emailFragment.strip();
        userIds = userIds == null || userIds.isEmpty() ? null : Set.copyOf(userIds);
    }

    public static AccountQuery unfiltered() {
        return new AccountQuery(null, null, null, null, null, null, null);
    }

    public AccountQuery withUserIds(@Nullable Collection<UUID> ids) {
        return new AccountQuery(
                emailFragment,
                ids == null ? null : Set.copyOf(ids),
                role, status, registeredFrom, registeredTo, activeSince);
    }
}
