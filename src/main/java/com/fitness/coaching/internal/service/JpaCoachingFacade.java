package com.fitness.coaching.internal.service;

import com.fitness.coaching.api.ActiveCoaching;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.coaching.internal.repository.CoachingStore;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single implementation of the access check (docs/02 §2.4).
 *
 * <p>{@code hasActiveRelation} and {@code hasActiveTrainer} go through {@link AccessCache} because
 * they are asked on nearly every request. {@code findActiveTrainerOf} and {@code activeClientsOf}
 * return identifiers rather than a yes or no and are asked rarely, so they read straight through —
 * caching them would add a second shape of stale data for no benefit.
 */
@Service
@RequiredArgsConstructor
public class JpaCoachingFacade implements CoachingFacade {

    private final CoachingStore store;
    private final AccessCache cache;

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveRelation(UUID trainerId, UUID clientId) {
        return cache.relation(trainerId, clientId, () -> store.existsActiveRelation(trainerId, clientId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasLiveRelation(UUID trainerId, UUID clientId) {
        return cache.liveRelation(trainerId, clientId, () -> store.existsLiveRelation(trainerId, clientId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> liveClientsOf(UUID trainerId) {
        return store.findLiveClientsOf(trainerId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findActiveTrainerOf(UUID clientId) {
        return store.findActiveTrainerOf(clientId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveTrainer(UUID clientId) {
        return cache.anyTrainer(clientId, () -> store.findActiveTrainerOf(clientId).isPresent());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> activeClientsOf(UUID trainerId) {
        return store.findActiveClientsOf(trainerId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> activeClientsAmong(UUID trainerId, Collection<UUID> clientIds) {
        return store.findActiveClientsAmong(trainerId, clientIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActiveCoaching> activeRelations() {
        return store.findActiveRelations();
    }

    @Override
    @Transactional(readOnly = true)
    public long countActiveRelations() {
        return store.countActiveRelations();
    }
}
