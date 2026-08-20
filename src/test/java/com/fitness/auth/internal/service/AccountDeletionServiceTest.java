package com.fitness.auth.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.auth.api.event.AccountDeletionRequested;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.RefreshTokenService;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The two halves of docs/03 §3.2: asking is reversible for thirty days, and the erasure that follows
 * is announced exactly once no matter how often the job runs.
 */
class AccountDeletionServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-17T10:00:00Z");

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final org.springframework.context.ApplicationEventPublisher events =
            mock(org.springframework.context.ApplicationEventPublisher.class);

    private AccountDeletionService serviceAt(Instant now) {
        return new AccountDeletionService(
                accounts, refreshTokens, events, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static Account activeAccount(UUID id) {
        return Account.register(id, "person@fitness.test", "{bcrypt}hash", true, NOW.minusSeconds(3600));
    }

    @Test
    void requestDeletion_schedulesErasure_revokesSessions_andAnnouncesIt() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        Instant erasedAfter = serviceAt(NOW).requestDeletion(accountId);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
        assertThat(erasedAfter).isEqualTo(NOW.plus(AccountDeletionService.GRACE_PERIOD));
        verify(refreshTokens).revokeAllSessions(accountId);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue())
                .isInstanceOfSatisfying(AccountDeletionRequested.class, event -> {
                    assertThat(event.accountId()).isEqualTo(accountId);
                    assertThat(event.occurredAt()).isEqualTo(NOW);
                    // docs/12 §12.4: the email about this renders from the event alone, so the
                    // date it announces travels with it rather than being recomputed elsewhere.
                    assertThat(event.erasesAt())
                            .isEqualTo(NOW.plus(AccountDeletionService.GRACE_PERIOD));
                });
    }

    /** Nothing is erased at request time — that is the entire point of the grace period. */
    @Test
    void requestDeletion_doesNotAnnounceErasure() {
        UUID accountId = UUID.randomUUID();
        when(accounts.findById(accountId)).thenReturn(Optional.of(activeAccount(accountId)));

        serviceAt(NOW).requestDeletion(accountId);

        verify(events, never()).publishEvent(any(AccountDeleted.class));
    }

    @Test
    void requestDeletion_fromAnUnverifiedAccount_isAllowed() {
        UUID accountId = UUID.randomUUID();
        Account account = Account.register(
                accountId, "person@fitness.test", "{bcrypt}hash", false, NOW.minusSeconds(3600));
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        serviceAt(NOW).requestDeletion(accountId);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
    }

    @Test
    void cancelDeletion_returnsTheAccountToTheStateItLeft() {
        UUID accountId = UUID.randomUUID();
        Account account = Account.register(
                accountId, "person@fitness.test", "{bcrypt}hash", false, NOW.minusSeconds(3600));
        account.requestDeletion(NOW.minusSeconds(60));
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        serviceAt(NOW).cancelDeletion(accountId);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    }

    @Test
    void requestDeletion_onABlockedAccount_isRejectedWithItsOwnCode() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        account.block("abuse", NOW.minusSeconds(60));
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> serviceAt(NOW).requestDeletion(accountId))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.ACCOUNT_DELETION_NOT_ALLOWED));
        verifyNoInteractions(events);
    }

    @Test
    void requestDeletion_whenAlreadyScheduled_isRejected() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        account.requestDeletion(NOW.minusSeconds(60));
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> serviceAt(NOW).requestDeletion(accountId))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.ACCOUNT_DELETION_NOT_ALLOWED));
    }

    @Test
    void requestDeletion_forAnUnknownAccount_is404() {
        UUID accountId = UUID.randomUUID();
        when(accounts.findById(accountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> serviceAt(NOW).requestDeletion(accountId))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.code()).isEqualTo(ErrorCode.ACCOUNT_NOT_FOUND));
    }

    @Test
    void finalizeDeletion_beforeTheGracePeriodExpires_doesNothing() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        account.requestDeletion(NOW);
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        Instant tooEarly = NOW.plus(AccountDeletionService.GRACE_PERIOD).minusSeconds(1);
        boolean erased = serviceAt(tooEarly).finalizeDeletion(accountId);

        assertThat(erased).isFalse();
        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
        verifyNoInteractions(events);
    }

    @Test
    void finalizeDeletion_afterTheGracePeriod_erasesAndAnnouncesIt() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        account.requestDeletion(NOW);
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));

        Instant due = NOW.plus(AccountDeletionService.GRACE_PERIOD);
        boolean erased = serviceAt(due).finalizeDeletion(accountId);

        assertThat(erased).isTrue();
        assertThat(account.getStatus()).isEqualTo(AccountStatus.DELETED);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue())
                .isInstanceOfSatisfying(AccountDeleted.class, event -> {
                    assertThat(event.userId()).isEqualTo(accountId);
                    assertThat(event.occurredAt()).isEqualTo(due);
                });
    }

    /**
     * The property the whole chain depends on: a second run must not tell every module to delete data
     * all over again, because {@code AccountDeleted} is the event that destroys things.
     */
    @Test
    void finalizeDeletion_runTwice_erasesOnceAndAnnouncesOnce() {
        UUID accountId = UUID.randomUUID();
        Account account = activeAccount(accountId);
        account.requestDeletion(NOW);
        when(accounts.findById(accountId)).thenReturn(Optional.of(account));
        AccountDeletionService service = serviceAt(NOW.plus(AccountDeletionService.GRACE_PERIOD));

        assertThat(service.finalizeDeletion(accountId)).isTrue();
        assertThat(service.finalizeDeletion(accountId)).isFalse();

        verify(events, times(1)).publishEvent(any(AccountDeleted.class));
    }

    @Test
    void findAccountsDueForDeletion_asksForRequestsOlderThanTheGracePeriod() {
        serviceAt(NOW).findAccountsDueForDeletion();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(accounts).findIdsAwaitingFinalDeletion(
                org.mockito.ArgumentMatchers.eq(AccountStatus.DELETION_REQUESTED),
                cutoff.capture(),
                any());
        assertThat(cutoff.getValue()).isEqualTo(NOW.minus(AccountDeletionService.GRACE_PERIOD));
    }
}
