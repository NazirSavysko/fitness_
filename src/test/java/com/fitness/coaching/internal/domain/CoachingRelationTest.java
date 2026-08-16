package com.fitness.coaching.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.coaching.api.RelationStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** docs/14 §14.2. Every listed transition works and nothing else does. */
class CoachingRelationTest {

    private static final Instant NOW = Instant.parse("2026-01-02T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID CLIENT = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID STRANGER = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    @Test
    void aClientRequestWaitsForTheTrainerAndViceVersa() {
        assertThat(fromClient().getStatus()).isEqualTo(RelationStatus.PENDING_TRAINER);
        assertThat(fromTrainer().getStatus()).isEqualTo(RelationStatus.PENDING_CLIENT);
        assertThat(fromClient().recipient()).isEqualTo(TRAINER);
        assertThat(fromClient().sender()).isEqualTo(CLIENT);
    }

    @Test
    void onlyTheRecipientCanAccept() {
        CoachingRelation relation = fromClient();

        assertThat(relation.accept(CLIENT, NOW)).isInstanceOf(TransitionOutcome.NotYourMove.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.PENDING_TRAINER);

        assertThat(relation.accept(TRAINER, NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.ACTIVE);
        assertThat(relation.getStartedAt()).isEqualTo(NOW);
    }

    @Test
    void onlyTheSenderCanCancel() {
        CoachingRelation relation = fromClient();

        assertThat(relation.cancel(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotYourMove.class);
        assertThat(relation.cancel(CLIENT, NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.CANCELLED);
    }

    @Test
    void onlyTheRecipientCanDecline() {
        CoachingRelation relation = fromTrainer();

        assertThat(relation.decline(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotYourMove.class);
        assertThat(relation.decline(CLIENT, NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.DECLINED);
    }

    @Test
    void anUnansweredRequestExpires() {
        CoachingRelation relation = fromClient();

        assertThat(relation.expire(NOW.plus(Duration.ofDays(31))))
                .isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.EXPIRED);
        assertThat(relation.getEndedBy()).as("nobody pressed anything").isNull();
    }

    @Test
    void eitherSideEndsAnActiveRelationshipWithoutTheOthersConsent() {
        assertThat(active().terminate(CLIENT, "moving away", NOW))
                .isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(active().terminate(TRAINER, null, NOW))
                .isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(active().terminate(STRANGER, null, NOW))
                .isInstanceOf(TransitionOutcome.NotYourMove.class);
    }

    @Test
    void aBlockSuspendsAndAnUnblockResumes() {
        CoachingRelation relation = active();

        assertThat(relation.suspend(NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.SUSPENDED);
        // docs/14 §14.2: suspension is not access.
        assertThat(relation.getStatus().grantsAccess()).isFalse();
        // It still occupies the client's single slot (docs/31 item 12).
        assertThat(relation.getStatus().occupiesClientSlot()).isTrue();

        assertThat(relation.resume(NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.ACTIVE);
    }

    @Test
    void aSuspendedRelationshipCanStillBeEnded() {
        CoachingRelation relation = active();
        relation.suspend(NOW);

        assertThat(relation.terminate(CLIENT, null, NOW)).isInstanceOf(TransitionOutcome.Applied.class);
        assertThat(relation.getStatus()).isEqualTo(RelationStatus.ENDED);
    }

    @Test
    void transitionsThatDocs14DoesNotListAreRejected() {
        CoachingRelation pending = fromClient();
        assertThat(pending.suspend(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(pending.resume(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(pending.terminate(CLIENT, null, NOW))
                .isInstanceOf(TransitionOutcome.NotAllowedFrom.class);

        CoachingRelation live = active();
        assertThat(live.accept(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(live.decline(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(live.cancel(CLIENT, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(live.expire(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
        assertThat(live.resume(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
    }

    /** A new collaboration is a new row; a terminal state is the end of this one. */
    @Test
    void terminalStatesAcceptNothingFurther() {
        for (CoachingRelation relation : terminalRelations()) {
            RelationStatus reached = relation.getStatus();
            assertThat(reached.terminal()).isTrue();

            assertThat(relation.accept(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.decline(TRAINER, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.cancel(CLIENT, NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.expire(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.terminate(CLIENT, null, NOW))
                    .isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.suspend(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);
            assertThat(relation.resume(NOW)).isInstanceOf(TransitionOutcome.NotAllowedFrom.class);

            assertThat(relation.getStatus()).as("nothing moved it").isEqualTo(reached);
        }
    }

    @Test
    void accessIsGrantedByActiveAndNothingElse() {
        for (RelationStatus status : RelationStatus.values()) {
            assertThat(status.grantsAccess())
                    .as("%s grants access", status)
                    .isEqualTo(status == RelationStatus.ACTIVE);
        }
    }

    private static java.util.List<CoachingRelation> terminalRelations() {
        CoachingRelation declined = fromClient();
        declined.decline(TRAINER, NOW);
        CoachingRelation cancelled = fromClient();
        cancelled.cancel(CLIENT, NOW);
        CoachingRelation expired = fromClient();
        expired.expire(NOW);
        CoachingRelation ended = active();
        ended.terminate(CLIENT, null, NOW);
        return java.util.List.of(declined, cancelled, expired, ended);
    }

    private static CoachingRelation fromClient() {
        return CoachingRelation.requestedByClient(UUID.randomUUID(), TRAINER, CLIENT, "please", NOW);
    }

    private static CoachingRelation fromTrainer() {
        return CoachingRelation.invitedByTrainer(UUID.randomUUID(), TRAINER, CLIENT, null, NOW);
    }

    private static CoachingRelation active() {
        CoachingRelation relation = fromClient();
        relation.accept(TRAINER, NOW);
        return relation;
    }
}
