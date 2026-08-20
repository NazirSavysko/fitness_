package com.fitness.auth.api;

import java.util.Map;
import java.util.Objects;

/**
 * The account half of the system metrics of docs/13 §13.1: counts, and nothing that identifies
 * anybody.
 *
 * <p>Computed here rather than in {@code admin} because these are aggregates over this module's
 * tables, and docs/20 §20.3 rule 1 says the module that owns the rows answers questions about them.
 */
public record AccountStatistics(
        long total,
        Map<ApplicationRole, Long> byRole,
        Map<AccountState, Long> byStatus,
        long activeLast7Days,
        long activeLast30Days
) {

    public AccountStatistics {
        Objects.requireNonNull(byRole, "byRole");
        Objects.requireNonNull(byStatus, "byStatus");
        byRole = Map.copyOf(byRole);
        byStatus = Map.copyOf(byStatus);
    }
}
