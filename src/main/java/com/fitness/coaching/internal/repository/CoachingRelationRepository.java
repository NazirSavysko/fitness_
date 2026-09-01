package com.fitness.coaching.internal.repository;

import com.fitness.coaching.api.ActiveCoaching;
import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.internal.domain.CoachingRelation;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CoachingRelationRepository extends JpaRepository<CoachingRelation, UUID> {

    /**
     * The access check, written once. docs/02 §2.4: if this query appears anywhere else, the two
     * copies will drift and only one of them will be fixed.
     */
    @Query("""
            SELECT CASE WHEN COUNT(relation) > 0 THEN TRUE ELSE FALSE END
              FROM CoachingRelation relation
             WHERE relation.trainerUserId = :trainerId
               AND relation.clientUserId = :clientId
               AND relation.status = com.fitness.coaching.api.RelationStatus.ACTIVE
            """)
    boolean existsActiveRelation(@Param("trainerId") UUID trainerId, @Param("clientId") UUID clientId);

    /**
     * The same check for a whole list, in one statement.
     *
     * <p>The per-pair form above is right for a route naming one client, where the answer is cached
     * and reused. The bulk activity endpoint of docs/09 §9.4 asks about up to two hundred people at
     * once on a cold cache, and asking two hundred times is the N+1 that docs/49 §7 item 7 exists to
     * forbid.
     *
     * <p>Returns the identifiers that answer yes. The ones missing from the answer are the ones the
     * caller may not see, and the caller drops them without saying which.
     */
    @Query("""
            SELECT relation.clientUserId
              FROM CoachingRelation relation
             WHERE relation.trainerUserId = :trainerId
               AND relation.clientUserId IN :clientIds
               AND relation.status = com.fitness.coaching.api.RelationStatus.ACTIVE
            """)
    List<UUID> findActiveClientIdsAmong(
            @Param("trainerId") UUID trainerId, @Param("clientIds") Collection<UUID> clientIds);

    @Query("""
            SELECT relation.trainerUserId
              FROM CoachingRelation relation
             WHERE relation.clientUserId = :clientId
               AND relation.status = com.fitness.coaching.api.RelationStatus.ACTIVE
            """)
    List<UUID> findActiveTrainerIds(@Param("clientId") UUID clientId);

    @Query("""
            SELECT relation.clientUserId
              FROM CoachingRelation relation
             WHERE relation.trainerUserId = :trainerId
               AND relation.status = com.fitness.coaching.api.RelationStatus.ACTIVE
             ORDER BY relation.startedAt DESC
            """)
    List<UUID> findActiveClientIds(@Param("trainerId") UUID trainerId);

    /** The slot of docs/31 item 12: ACTIVE or SUSPENDED both occupy it. */
    @Query("""
            SELECT relation
              FROM CoachingRelation relation
             WHERE relation.clientUserId = :clientId
               AND relation.status IN (com.fitness.coaching.api.RelationStatus.ACTIVE,
                                       com.fitness.coaching.api.RelationStatus.SUSPENDED)
            """)
    Optional<CoachingRelation> findOccupyingSlot(@Param("clientId") UUID clientId);

    Optional<CoachingRelation> findByTrainerUserIdAndClientUserIdAndStatusIn(
            UUID trainerUserId, UUID clientUserId, Collection<RelationStatus> statuses);

    /** How many collaborations are live right now, for the metrics of docs/13 §13.1. */
    long countByStatus(RelationStatus status);

    /** The trainer's client list of docs/09 §9.4 step 1, newest collaboration first. */
    Page<CoachingRelation> findByTrainerUserIdAndStatusOrderByStartedAtDescIdAsc(
            UUID trainerUserId, RelationStatus status, Pageable pageable);

    Page<CoachingRelation> findByTrainerUserIdOrClientUserId(
            UUID trainerUserId, UUID clientUserId, Pageable pageable);

    /** Everything a block or an account deletion has to touch for one person. */
    @Query("""
            SELECT relation
              FROM CoachingRelation relation
             WHERE (relation.trainerUserId = :userId OR relation.clientUserId = :userId)
               AND relation.status IN :statuses
            """)
    List<CoachingRelation> findByPartyAndStatuses(
            @Param("userId") UUID userId, @Param("statuses") Collection<RelationStatus> statuses);

    @Query("""
            SELECT relation.id
              FROM CoachingRelation relation
             WHERE relation.status IN (com.fitness.coaching.api.RelationStatus.PENDING_TRAINER,
                                       com.fitness.coaching.api.RelationStatus.PENDING_CLIENT)
               AND relation.createdAt <= :cutoff
             ORDER BY relation.createdAt ASC
            """)
    List<UUID> findExpiredRequestIds(@Param("cutoff") Instant cutoff, Pageable pageable);

    @Query("""
            SELECT new com.fitness.coaching.api.ActiveCoaching(
                       relation.trainerUserId, relation.clientUserId)
              FROM CoachingRelation relation
             WHERE relation.status = com.fitness.coaching.api.RelationStatus.ACTIVE
             ORDER BY relation.trainerUserId ASC, relation.clientUserId ASC
            """)
    List<ActiveCoaching> findActiveRelations();

    /**
     * The active check widened to a set of statuses, for the one caller that treats a suspended
     * collaboration as still existing: {@code chat} keeps the history readable through a block
     * (docs/10 §10.2, docs/09 §9.5).
     */
    @Query("""
            SELECT CASE WHEN COUNT(relation) > 0 THEN TRUE ELSE FALSE END
              FROM CoachingRelation relation
             WHERE relation.trainerUserId = :trainerId
               AND relation.clientUserId = :clientId
               AND relation.status IN :statuses
            """)
    boolean existsRelationWithStatus(
            @Param("trainerId") UUID trainerId,
            @Param("clientId") UUID clientId,
            @Param("statuses") Collection<RelationStatus> statuses);

    @Query("""
            SELECT relation.clientUserId
              FROM CoachingRelation relation
             WHERE relation.trainerUserId = :trainerId
               AND relation.status IN :statuses
             ORDER BY relation.startedAt DESC
            """)
    List<UUID> findClientIdsWithStatus(
            @Param("trainerId") UUID trainerId,
            @Param("statuses") Collection<RelationStatus> statuses);
}
