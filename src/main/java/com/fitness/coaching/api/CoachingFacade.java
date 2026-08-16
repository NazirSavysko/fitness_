package com.fitness.coaching.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The one place the question "may this trainer see this client's data?" is answered.
 *
 * <p>docs/02 §2.4: it is asked from four modules, so it is implemented once. A second copy of the
 * query somewhere else is a future bug — the two drift, and only one of them gets fixed.
 *
 * <p>Answers are cached, including the negative ones, and the cache is dropped on every status
 * change after the transaction commits. A stale entry here is a trainer reading a client's diary
 * after the collaboration ended.
 */
public interface CoachingFacade {

    /** True only while the relationship is {@code ACTIVE}. Suspension is not access. */
    boolean hasActiveRelation(UUID trainerId, UUID clientId);

    Optional<UUID> findActiveTrainerOf(UUID clientId);

    boolean hasActiveTrainer(UUID clientId);

    List<UUID> activeClientsOf(UUID trainerId);
}
