package com.fitness.auth.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * docs/14 §14.1. The account lifecycle allows exactly the transitions listed there and no others, and
 * the two deletion steps are the ones with no way back — so the guards matter more here than anywhere
 * else in the module.
 */
class AccountDeletionTransitionsTest {

    private static final Instant NOW = Instant.parse("2026-08-17T10:00:00Z");

    private static Account active() {
        return Account.register(UUID.randomUUID(), "person@fitness.test", "{bcrypt}hash", true, NOW);
    }

    private static Account unverified() {
        return Account.register(UUID.randomUUID(), "person@fitness.test", "{bcrypt}hash", false, NOW);
    }

    @Test
    void requestDeletion_fromActive_schedulesDeletionAndStopsSignIn() {
        Account account = active();

        account.requestDeletion(NOW);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
        assertThat(account.getDeletionRequestedAt()).isEqualTo(NOW);
        assertThat(account.canAuthenticate()).isFalse();
    }

    /**
     * The record must not be permanent because of an email somebody never opened. Allowed by docs/14
     * §14.1 after the phase 2 audit.
     */
    @Test
    void requestDeletion_fromUnverified_isAllowed() {
        Account account = unverified();

        account.requestDeletion(NOW);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
    }

    @Test
    void requestDeletion_whenBlocked_isRejected() {
        Account account = active();
        account.block("spam", NOW);

        assertThatThrownBy(() -> account.requestDeletion(NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BLOCKED");
    }

    /** Asking twice must not push the erasure date back by another thirty days. */
    @Test
    void requestDeletion_twice_isRejectedAndKeepsTheOriginalDate() {
        Account account = active();
        account.requestDeletion(NOW);

        assertThatThrownBy(() -> account.requestDeletion(NOW.plusSeconds(86_400)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(account.getDeletionRequestedAt()).isEqualTo(NOW);
    }

    @Test
    void cancelDeletion_returnsAnActiveAccountToActive() {
        Account account = active();
        account.requestDeletion(NOW);

        account.cancelDeletion(NOW.plusSeconds(60));

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getDeletionRequestedAt()).isNull();
        assertThat(account.canAuthenticate()).isTrue();
    }

    /** docs/14 §14.1: back to the state it left, not always to ACTIVE. */
    @Test
    void cancelDeletion_returnsAnUnverifiedAccountToUnverified() {
        Account account = unverified();
        account.requestDeletion(NOW);

        account.cancelDeletion(NOW.plusSeconds(60));

        assertThat(account.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
        assertThat(account.isEmailVerified()).isFalse();
    }

    @Test
    void cancelDeletion_onAnAccountThatNeverAsked_isRejected() {
        assertThatThrownBy(() -> active().cancelDeletion(NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ACTIVE");
    }

    @Test
    void markDeleted_onlyFollowsARequest() {
        assertThatThrownBy(() -> active().markDeleted(NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ACTIVE");
    }

    @Test
    void markDeleted_isTerminal() {
        Account account = active();
        account.requestDeletion(NOW);

        account.markDeleted(NOW.plusSeconds(60));

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(account.canAuthenticate()).isFalse();
        assertThatThrownBy(() -> account.markDeleted(NOW.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> account.requestDeletion(NOW.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> account.cancelDeletion(NOW.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class);
    }

    /**
     * docs/14 §14.1: the row stays as an anchor for anonymised references, but stops carrying personal
     * data. The address is released so the person can come back as somebody new.
     */
    @Test
    void markDeleted_scrubsThePersonalDataAndReleasesTheAddress() {
        Account account = active();
        UUID id = account.getId();
        Instant createdAt = account.getCreatedAt();
        account.block("under review", NOW);
        account.unblock(NOW);
        account.requestDeletion(NOW);

        account.markDeleted(NOW.plusSeconds(60));

        assertThat(account.getId()).as("the anchor survives").isEqualTo(id);
        assertThat(account.getCreatedAt()).as("when it existed survives").isEqualTo(createdAt);
        assertThat(account.getEmail()).isEqualTo("deleted-" + id + "@deleted.invalid");
        assertThat(account.getEmail()).doesNotContain("person@fitness.test");
        assertThat(account.getPasswordHash()).isEqualTo("{erased}");
        assertThat(account.getBlockedReason()).isNull();
        assertThat(account.getDeletionRequestedAt()).isNull();
    }

    @Test
    void isDeletableAt_onlyOnceTheGracePeriodHasRunOut() {
        Account account = active();
        account.requestDeletion(NOW);

        assertThat(account.isDeletableAt(NOW.minusSeconds(1))).isFalse();
        assertThat(account.isDeletableAt(NOW)).isTrue();
        assertThat(account.isDeletableAt(NOW.plusSeconds(1))).isTrue();
    }

    @Test
    void isDeletableAt_isFalseForAnAccountThatNeverAsked() {
        assertThat(active().isDeletableAt(NOW.plusSeconds(86_400))).isFalse();
    }
}
