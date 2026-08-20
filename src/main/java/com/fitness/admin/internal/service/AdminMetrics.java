package com.fitness.admin.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import java.time.Instant;
import java.util.Map;

/**
 * The observation numbers of docs/13 §13.1.
 *
 * <p>Aggregates only. Every one of these arrives from the module that owns the rows as a single
 * number, so there is no query in this module against another module's tables and nothing on this
 * page that could identify anybody.
 *
 * @param computedAt when these numbers were taken, since they are cached and a number with no age
 *                   on it invites somebody to trust it as live
 */
public record AdminMetrics(
        long accountsTotal,
        Map<ApplicationRole, Long> accountsByRole,
        Map<AccountState, Long> accountsByStatus,
        long accountsActiveLast7Days,
        long accountsActiveLast30Days,
        long workoutsTotal,
        long workoutsLast7Days,
        long activeCoachingRelations,
        long storedFileCount,
        long storedBytes,
        long catalogueExercises,
        long pendingSubmissions,
        Instant computedAt
) {

    public AdminMetrics {
        accountsByRole = Map.copyOf(accountsByRole);
        accountsByStatus = Map.copyOf(accountsByStatus);
    }
}
