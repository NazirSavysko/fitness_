package com.fitness.plan.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything another module may ask of {@code plan}. The dependency runs one way only: nothing
 * here knows that {@code workout} exists.
 */
public interface PlanFacade {

    Optional<UUID> findActivePlanId(UUID userId);

    List<PlanDaySummary> listDaysOfActivePlan(UUID userId);

    /**
     * The complete frozen structure of one training day, with simple mode already expanded into
     * concrete planned sets. Returns empty when the day does not exist or the user may not read it.
     */
    Optional<PlanDaySnapshot> getDaySnapshot(UUID planDayId, UUID userId);
}
