package com.fitness.coaching.internal.service;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.coaching.api.RelationStatus;
import com.fitness.coaching.api.event.CoachingRelationDeclined;
import com.fitness.coaching.api.event.CoachingRelationEnded;
import com.fitness.coaching.api.event.CoachingRelationRequested;
import com.fitness.coaching.api.event.CoachingRelationEstablished;
import com.fitness.coaching.api.event.CoachingRelationResumed;
import com.fitness.coaching.api.event.CoachingRelationSuspended;
import com.fitness.coaching.internal.domain.CoachingRelation;
import com.fitness.coaching.internal.domain.TransitionOutcome;
import com.fitness.coaching.internal.repository.CoachingStore;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.user.api.UserFacade;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The rules of docs/09 §9.3, enforced in the service layer, and the transitions of docs/14 §14.2,
 * enforced in the aggregate.
 *
 * <p>Every transition publishes {@link RelationStatusChanged} so the cache is dropped after commit,
 * and — where another module cares — one of the four public events. Nothing here calls {@code plan},
 * {@code workout}, {@code chat} or {@code notification}: this module publishes and forgets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CoachingService {

    /** docs/09 §9.3: a request nobody answered for thirty days is gone. */
    static final Duration REQUEST_LIFETIME = Duration.ofDays(30);

    private final CoachingStore store;
    private final UserFacade users;
    private final CurrentUserProvider currentUsers;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** A client asks a trainer to take them on. */
    @Transactional
    public CoachingRelation requestTrainer(UUID trainerId, @Nullable String message) {
        CurrentUser client = verifiedUser();
        requireNoActiveTrainer(client.userId());
        requireNoPendingRequest(trainerId, client.userId());
        requireTrainerAcceptingClients(trainerId);
        CoachingRelation relation = persist(CoachingRelation.requestedByClient(
                UUID.randomUUID(), trainerId, client.userId(), message, clock.instant()));
        announceRequest(relation, client.userId(), trainerId);
        return relation;
    }

    /** A trainer invites somebody. */
    @Transactional
    public CoachingRelation inviteClient(UUID clientId, @Nullable String message) {
        CurrentUser trainer = verifiedTrainer();
        requireNoActiveTrainer(clientId);
        requireNoPendingRequest(trainer.userId(), clientId);
        CoachingRelation relation = persist(CoachingRelation.invitedByTrainer(
                UUID.randomUUID(), trainer.userId(), clientId, message, clock.instant()));
        announceRequest(relation, trainer.userId(), clientId);
        return relation;
    }

    @Transactional
    public CoachingRelation accept(UUID relationId) {
        CurrentUser user = verifiedUser();
        CoachingRelation relation = requireVisible(relationId, user.userId());
        // The slot is checked here for a clear error, but the partial unique index is what actually
        // guarantees it: two accepts arriving together both pass this check.
        requireNoActiveTrainer(relation.getClientUserId());
        CoachingErrors.require(relation.accept(user.userId(), clock.instant()));
        flushDetectingSlotConflict(relation);
        announce(relation);
        events.publishEvent(new CoachingRelationEstablished(
                UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                relation.getClientUserId(), clock.instant()));
        return relation;
    }

    @Transactional
    public CoachingRelation decline(UUID relationId) {
        return closeByUser(relationId, (relation, actor) ->
                relation.decline(actor, clock.instant()), false);
    }

    @Transactional
    public CoachingRelation cancel(UUID relationId) {
        return closeByUser(relationId, (relation, actor) ->
                relation.cancel(actor, clock.instant()), false);
    }

    /** docs/09 §9.3: either side, without the other's consent. */
    @Transactional
    public CoachingRelation terminate(UUID relationId, @Nullable String reason) {
        return closeByUser(relationId, (relation, actor) ->
                relation.terminate(actor, reason, clock.instant()), true);
    }

    @Transactional(readOnly = true)
    public Page<CoachingRelation> list(Pageable pageable) {
        CurrentUser user = verifiedUser();
        return store.listFor(user.userId(), pageable);
    }

    @Transactional(readOnly = true)
    public CoachingRelation get(UUID relationId) {
        CurrentUser user = verifiedUser();
        return requireVisible(relationId, user.userId());
    }

    /** docs/21 §21.2. Called by the account listener, never by a person. */
    @Transactional
    public int suspendAllOf(UUID userId) {
        int suspended = 0;
        for (CoachingRelation relation : store.findLiveRelationsOf(userId)) {
            if (relation.suspend(clock.instant()) instanceof TransitionOutcome.Applied) {
                announce(relation);
                events.publishEvent(new CoachingRelationSuspended(
                        UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                        relation.getClientUserId(), userId, clock.instant()));
                suspended++;
            }
        }
        return suspended;
    }

    @Transactional
    public int resumeAllOf(UUID userId) {
        int resumed = 0;
        for (CoachingRelation relation : store.findSuspendedRelationsOf(userId)) {
            if (relation.resume(clock.instant()) instanceof TransitionOutcome.Applied) {
                announce(relation);
                events.publishEvent(new CoachingRelationResumed(
                        UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                        relation.getClientUserId(), clock.instant()));
                resumed++;
            }
        }
        return resumed;
    }

    /** docs/21 §21.1: a deleted account leaves nobody coaching anybody. */
    @Transactional
    public int terminateAllOf(UUID userId) {
        int ended = 0;
        for (CoachingRelation relation : store.findLiveRelationsOf(userId)) {
            if (relation.terminateForAccountDeletion(clock.instant())
                    instanceof TransitionOutcome.Applied) {
                announce(relation);
                events.publishEvent(new CoachingRelationEnded(
                        UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                        relation.getClientUserId(), null, clock.instant()));
                ended++;
            }
        }
        return ended;
    }

    /** One request, expired by the daily job. Returns whether this call was the one that expired it. */
    @Transactional
    public boolean expire(UUID relationId) {
        CoachingRelation relation = store.findById(relationId).orElse(null);
        if (relation == null
                || !(relation.expire(clock.instant()) instanceof TransitionOutcome.Applied)) {
            return false;
        }
        announce(relation);
        announceRefusal(relation);
        return true;
    }

    private CoachingRelation closeByUser(
            UUID relationId, Transition transition, boolean announceEnding) {
        CurrentUser user = verifiedUser();
        CoachingRelation relation = requireVisible(relationId, user.userId());
        CoachingErrors.require(transition.apply(relation, user.userId()));
        announce(relation);
        if (announceEnding) {
            events.publishEvent(new CoachingRelationEnded(
                    UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                    relation.getClientUserId(), user.userId(), clock.instant()));
        } else {
            announceRefusal(relation);
        }
        return relation;
    }

    /** Raised on every transition so the cache is dropped once the transaction commits. */
    private void announce(CoachingRelation relation) {
        events.publishEvent(
                new RelationStatusChanged(relation.getTrainerUserId(), relation.getClientUserId()));
    }

    /**
     * docs/21 §21.7: the recipient has to hear that somebody wants to work with them. Both parties
     * and the direction travel with the event, so {@code notification} can render the message
     * without asking this module anything (docs/12 §12.4).
     */
    private void announceRequest(CoachingRelation relation, UUID senderId, UUID recipientId) {
        events.publishEvent(new CoachingRelationRequested(
                UUID.randomUUID(), relation.getId(), senderId, recipientId,
                relation.getRequestedBy(), relation.getRequestMessage(), clock.instant()));
    }

    /**
     * A request that ended without becoming a collaboration -- declined, cancelled or expired. One
     * event covers the three, because only the wording of the message differs.
     */
    private void announceRefusal(CoachingRelation relation) {
        events.publishEvent(new CoachingRelationDeclined(
                UUID.randomUUID(), relation.getId(), relation.getTrainerUserId(),
                relation.getClientUserId(), relation.getStatus(), clock.instant()));
    }

    private CoachingRelation persist(CoachingRelation relation) {
        try {
            CoachingRelation saved = store.save(relation);
            store.flush();
            return saved;
        } catch (DataIntegrityViolationException collision) {
            throw new ConflictException(
                    ErrorCode.COACHING_REQUEST_ALREADY_PENDING,
                    "A request between these two people is already waiting for an answer");
        }
    }

    /**
     * docs/31 item 12 is guaranteed by the partial unique index, not by the check above it. Two
     * accepts arriving at the same instant both read "no active trainer"; only the database refuses
     * the second, and the refusal is turned into the same error the check would have given.
     */
    private void flushDetectingSlotConflict(CoachingRelation relation) {
        try {
            store.flush();
        } catch (DataIntegrityViolationException collision) {
            throw new ConflictException(
                    ErrorCode.COACHING_CLIENT_ALREADY_HAS_TRAINER,
                    "This person already has an active trainer");
        }
    }

    private CoachingRelation requireVisible(UUID relationId, UUID userId) {
        CoachingRelation relation = store.findById(relationId).orElseThrow(CoachingErrors::notFound);
        if (!relation.involves(userId)) {
            throw CoachingErrors.notFound();
        }
        return relation;
    }

    private void requireNoActiveTrainer(UUID clientId) {
        store.findOccupyingSlot(clientId).ifPresent(existing -> {
            throw new ConflictException(
                    ErrorCode.COACHING_CLIENT_ALREADY_HAS_TRAINER,
                    "This person already has "
                            + (existing.getStatus() == RelationStatus.SUSPENDED
                                    ? "a suspended relationship, which still occupies the slot"
                                    : "an active trainer"));
        });
    }

    private void requireNoPendingRequest(UUID trainerId, UUID clientId) {
        store.findPendingBetween(trainerId, clientId).ifPresent(existing -> {
            throw new ConflictException(
                    ErrorCode.COACHING_REQUEST_ALREADY_PENDING,
                    "A request between these two people is already waiting for an answer");
        });
    }

    /** docs/09 §9.3: a trainer who has switched off new clients cannot be asked. */
    private void requireTrainerAcceptingClients(UUID trainerId) {
        if (!users.requirePublicTrainer(trainerId).acceptingClients()) {
            throw new ConflictException(
                    ErrorCode.COACHING_TRAINER_NOT_ACCEPTING,
                    "This trainer is not taking on new clients");
        }
    }

    private CurrentUser verifiedUser() {
        CurrentUser user = currentUsers.requireCurrentUser();
        if (!user.emailVerified()) {
            throw new ForbiddenException(
                    ErrorCode.EMAIL_NOT_VERIFIED, "A verified email address is required");
        }
        return user;
    }

    private CurrentUser verifiedTrainer() {
        CurrentUser user = verifiedUser();
        if (!user.hasRole(ApplicationRole.TRAINER)) {
            throw new ForbiddenException(
                    ErrorCode.COACHING_TRAINER_ROLE_REQUIRED, "The trainer role is required");
        }
        return user;
    }

    @FunctionalInterface
    private interface Transition {
        TransitionOutcome apply(CoachingRelation relation, UUID actorId);
    }
}
