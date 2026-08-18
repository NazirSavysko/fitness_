package com.fitness.coaching.internal.domain;

import com.fitness.coaching.api.RequestedBy;
import com.fitness.coaching.api.RelationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * One collaboration between a trainer and a client, from the first request to the end.
 *
 * <p>The status has no setter. Every change is one of the intention-revealing methods below, each
 * of which refuses a transition docs/14 §14.2 does not list, so the eight states cannot be reached
 * in an order the specification forbids. The four terminal states accept nothing at all: a new
 * collaboration is a new row.
 */
@Getter
@Entity
@Table(schema = "coaching_data", name = "coaching_relation")
public class CoachingRelation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "trainer_user_id", nullable = false, updatable = false)
    private UUID trainerUserId;

    @Column(name = "client_user_id", nullable = false, updatable = false)
    private UUID clientUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RelationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_by", nullable = false, updatable = false, length = 8)
    private RequestedBy requestedBy;

    @Nullable
    @Column(name = "request_message", length = 1000)
    private String requestMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Nullable
    @Column(name = "started_at")
    private Instant startedAt;

    @Nullable
    @Column(name = "ended_at")
    private Instant endedAt;

    @Nullable
    @Column(name = "ended_by")
    private UUID endedBy;

    @Nullable
    @Column(name = "end_reason", length = 1000)
    private String endReason;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected CoachingRelation() {
    }

    private CoachingRelation(
            UUID id,
            UUID trainerUserId,
            UUID clientUserId,
            RelationStatus status,
            RequestedBy requestedBy,
            @Nullable String requestMessage,
            Instant now
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.trainerUserId = Objects.requireNonNull(trainerUserId, "trainerUserId");
        this.clientUserId = Objects.requireNonNull(clientUserId, "clientUserId");
        if (trainerUserId.equals(clientUserId)) {
            throw new IllegalArgumentException("A trainer cannot coach themselves");
        }
        this.status = status;
        this.requestedBy = requestedBy;
        this.requestMessage = text(requestMessage);
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    /** The client asks a trainer to take them on. */
    public static CoachingRelation requestedByClient(
            UUID id, UUID trainerUserId, UUID clientUserId, @Nullable String message, Instant now) {
        return new CoachingRelation(
                id, trainerUserId, clientUserId, RelationStatus.PENDING_TRAINER,
                RequestedBy.CLIENT, message, now);
    }

    /** The trainer invites somebody. */
    public static CoachingRelation invitedByTrainer(
            UUID id, UUID trainerUserId, UUID clientUserId, @Nullable String message, Instant now) {
        return new CoachingRelation(
                id, trainerUserId, clientUserId, RelationStatus.PENDING_CLIENT,
                RequestedBy.TRAINER, message, now);
    }

    /** Only the side that did not send the request may accept it. */
    public TransitionOutcome accept(UUID actorId, Instant now) {
        if (!status.awaitingAnswer()) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        if (!actorId.equals(recipient())) {
            return new TransitionOutcome.NotYourMove(
                    "Only the person the request was sent to can accept it");
        }
        status = RelationStatus.ACTIVE;
        startedAt = now;
        touch(now);
        return new TransitionOutcome.Applied(status);
    }

    /** Only the recipient may decline. */
    public TransitionOutcome decline(UUID actorId, Instant now) {
        if (!status.awaitingAnswer()) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        if (!actorId.equals(recipient())) {
            return new TransitionOutcome.NotYourMove(
                    "Only the person the request was sent to can decline it");
        }
        return close(RelationStatus.DECLINED, actorId, null, now);
    }

    /** Only the side that sent it may take it back. */
    public TransitionOutcome cancel(UUID actorId, Instant now) {
        if (!status.awaitingAnswer()) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        if (!actorId.equals(sender())) {
            return new TransitionOutcome.NotYourMove("Only the sender can cancel a request");
        }
        return close(RelationStatus.CANCELLED, actorId, null, now);
    }

    /** docs/09 §9.3: thirty days without an answer and the request is gone. */
    public TransitionOutcome expire(Instant now) {
        if (!status.awaitingAnswer()) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        return close(RelationStatus.EXPIRED, null, "No answer within the request window", now);
    }

    /** docs/09 §9.3: either side ends it, without the other's consent. */
    public TransitionOutcome terminate(UUID actorId, @Nullable String reason, Instant now) {
        if (status != RelationStatus.ACTIVE && status != RelationStatus.SUSPENDED) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        if (!actorId.equals(trainerUserId) && !actorId.equals(clientUserId)) {
            return new TransitionOutcome.NotYourMove("Only a party to the relationship can end it");
        }
        return close(RelationStatus.ENDED, actorId, reason, now);
    }

    /** Ending because an account is being deleted: nobody pressed anything. */
    public TransitionOutcome terminateForAccountDeletion(Instant now) {
        if (status != RelationStatus.ACTIVE && status != RelationStatus.SUSPENDED) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        return close(RelationStatus.ENDED, null, "The account was deleted", now);
    }

    /** docs/21 §21.2: a block pauses the collaboration rather than severing it. */
    public TransitionOutcome suspend(Instant now) {
        if (status != RelationStatus.ACTIVE) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        status = RelationStatus.SUSPENDED;
        touch(now);
        return new TransitionOutcome.Applied(status);
    }

    public TransitionOutcome resume(Instant now) {
        if (status != RelationStatus.SUSPENDED) {
            return new TransitionOutcome.NotAllowedFrom(status);
        }
        status = RelationStatus.ACTIVE;
        touch(now);
        return new TransitionOutcome.Applied(status);
    }

    public boolean involves(UUID userId) {
        return trainerUserId.equals(userId) || clientUserId.equals(userId);
    }

    /** Whoever has to answer: the opposite side from the one that asked. */
    public UUID recipient() {
        return switch (requestedBy) {
            case CLIENT -> trainerUserId;
            case TRAINER -> clientUserId;
        };
    }

    public UUID sender() {
        return switch (requestedBy) {
            case CLIENT -> clientUserId;
            case TRAINER -> trainerUserId;
        };
    }

    public long version() {
        return version == null ? 0L : version;
    }

    private TransitionOutcome close(
            RelationStatus target, @Nullable UUID actorId, @Nullable String reason, Instant now) {
        status = target;
        endedAt = now;
        endedBy = actorId;
        endReason = text(reason);
        touch(now);
        return new TransitionOutcome.Applied(status);
    }

    private void touch(Instant now) {
        updatedAt = now.isBefore(createdAt) ? createdAt : now;
    }

    private static @Nullable String text(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim();
        if (candidate.isEmpty()) {
            return null;
        }
        if (candidate.length() > 1000) {
            throw new IllegalArgumentException("A message may be at most 1000 characters");
        }
        return candidate;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof CoachingRelation relation && id != null && id.equals(relation.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "CoachingRelation{id=" + id + ", status=" + status + "}";
    }
}
