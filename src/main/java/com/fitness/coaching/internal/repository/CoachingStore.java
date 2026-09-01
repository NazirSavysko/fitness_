package com.fitness.coaching.internal.repository;

import com.fitness.coaching.api.ActiveCoaching;
import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.internal.domain.CoachingRelation;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** The only way into the table of this module. */
@Repository
@RequiredArgsConstructor
public class CoachingStore {

    private static final Set<RelationStatus> PENDING =
            Set.of(RelationStatus.PENDING_TRAINER, RelationStatus.PENDING_CLIENT);
    private static final Set<RelationStatus> LIVE =
            Set.of(RelationStatus.ACTIVE, RelationStatus.SUSPENDED);

    private final CoachingRelationRepository relations;

    public boolean existsActiveRelation(UUID trainerId, UUID clientId) {
        return relations.existsActiveRelation(trainerId, clientId);
    }

    /** docs/09 §9.5: a suspended collaboration still exists, it is only frozen. */
    public boolean existsLiveRelation(UUID trainerId, UUID clientId) {
        return relations.existsRelationWithStatus(trainerId, clientId, LIVE);
    }

    public List<UUID> findLiveClientsOf(UUID trainerId) {
        return relations.findClientIdsWithStatus(trainerId, LIVE);
    }

    public Optional<UUID> findActiveTrainerOf(UUID clientId) {
        return relations.findActiveTrainerIds(clientId).stream().findFirst();
    }

    public List<UUID> findActiveClientsOf(UUID trainerId) {
        return relations.findActiveClientIds(trainerId);
    }

    /** Which of these people the trainer is actively coaching, in one statement. */
    public Set<UUID> findActiveClientsAmong(UUID trainerId, Collection<UUID> clientIds) {
        return clientIds.isEmpty()
                ? Set.of()
                : Set.copyOf(relations.findActiveClientIdsAmong(trainerId, clientIds));
    }

    /** The trainer's active clients, a page at a time (docs/09 §9.4 step 1). */
    public Page<CoachingRelation> listActiveClientsOf(UUID trainerId, Pageable pageable) {
        return relations.findByTrainerUserIdAndStatusOrderByStartedAtDescIdAsc(
                trainerId, RelationStatus.ACTIVE, pageable);
    }

    public long countActiveRelations() {
        return relations.countByStatus(RelationStatus.ACTIVE);
    }

    public List<ActiveCoaching> findActiveRelations() {
        return relations.findActiveRelations();
    }

    public Optional<CoachingRelation> findOccupyingSlot(UUID clientId) {
        return relations.findOccupyingSlot(clientId);
    }

    public Optional<CoachingRelation> findPendingBetween(UUID trainerId, UUID clientId) {
        return relations.findByTrainerUserIdAndClientUserIdAndStatusIn(trainerId, clientId, PENDING);
    }

    public Optional<CoachingRelation> findById(UUID relationId) {
        return relations.findById(relationId);
    }

    public Page<CoachingRelation> listFor(UUID userId, Pageable pageable) {
        int size = Math.max(1, Math.min(pageable.getPageSize(), 100));
        return relations.findByTrainerUserIdOrClientUserId(userId, userId, PageRequest.of(
                Math.max(pageable.getPageNumber(), 0), size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
    }

    public List<CoachingRelation> findLiveRelationsOf(UUID userId) {
        return relations.findByPartyAndStatuses(userId, LIVE);
    }

    public List<CoachingRelation> findSuspendedRelationsOf(UUID userId) {
        return relations.findByPartyAndStatuses(userId, Set.of(RelationStatus.SUSPENDED));
    }

    public List<UUID> findExpiredRequestIds(Instant cutoff, int limit) {
        return relations.findExpiredRequestIds(cutoff, PageRequest.of(0, Math.max(1, limit)));
    }

    public CoachingRelation save(CoachingRelation relation) {
        return relations.save(relation);
    }

    public void flush() {
        relations.flush();
    }
}
