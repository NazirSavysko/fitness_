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

    /**
     * True while the relationship is {@code ACTIVE} <em>or</em> {@code SUSPENDED}.
     *
     * <p>The distinction exists for one caller. docs/09 §9.5 suspends a collaboration rather than
     * ending it when an account is blocked, and docs/10 §10.2 leaves the conversation readable
     * through that: a suspended pair may still read their history, but neither may write to it.
     * Everywhere else, "may this trainer act on this client's data?" is
     * {@link #hasActiveRelation} and suspension is a no.
     */
    boolean hasLiveRelation(UUID trainerId, UUID clientId);

    Optional<UUID> findActiveTrainerOf(UUID clientId);

    boolean hasActiveTrainer(UUID clientId);

    List<UUID> activeClientsOf(UUID trainerId);

    /**
     * The clients of a trainer whose relationship is {@code ACTIVE} or {@code SUSPENDED}.
     *
     * <p>The bulk form of {@link #hasLiveRelation}, so a caller that would otherwise ask the
     * question once per conversation can ask it once per request instead.
     */
    List<UUID> liveClientsOf(UUID trainerId);

    /**
     * Every live pair, for the jobs that have to sweep all of them.
     *
     * <p>Needed because a job cannot start from a trainer it does not know about. docs/21 §21.6 gives
     * the client-inactivity sweep to {@code workout}, which sits above this module and may ask it
     * questions -- the reverse would invert the dependency order of docs/20 §20.3.
     *
     * <p>Not cached: a sweep wants the truth once a day, and caching a whole-table answer beside the
     * per-pair cache would be a second source of it.
     */
    List<ActiveCoaching> activeRelations();

    /**
     * How many collaborations are live right now.
     *
     * <p>Added for the metrics page of docs/13 §13.1. A number rather than the list above, because
     * an administrator needs the total and has no business with the pairs.
     */
    long countActiveRelations();
}
