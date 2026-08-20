package com.fitness.admin.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.admin.internal.domain.AdminAction;
import com.fitness.auth.api.AccountRecord;
import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountSummary;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import com.fitness.workout.api.WorkoutFacade;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/13 §13.1 and §13.4, and the refusals that go with them. */
class AdminAccountServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID SUBJECT = UUID.randomUUID();

    private final AuthFacade accounts = mock(AuthFacade.class);
    private final UserFacade users = mock(UserFacade.class);
    private final WorkoutFacade workouts = mock(WorkoutFacade.class);
    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final AdminAuditLog audit = mock(AdminAuditLog.class);

    private final AdminAccountService service = new AdminAccountService(
            accounts, users, workouts, coaching, currentUsers, audit);

    @BeforeEach
    void signedInAsAnAdministrator() {
        when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                ADMIN, "admin@example.test", true, Set.of(ApplicationRole.ADMIN)));
        when(accounts.findById(SUBJECT)).thenReturn(Optional.of(new AccountSummary(
                SUBJECT, "ada@example.test", true, Set.of(ApplicationRole.USER), AccountState.ACTIVE)));
    }

    /** docs/13 §13.4: mandatory, and a whitespace-only reason is not one. */
    @Test
    void blockingWithoutAReasonIsRefused() {
        assertThatThrownBy(() -> service.block(SUBJECT, null, "10.0.0.1"))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.code()).isEqualTo(ErrorCode.ADMIN_REASON_REQUIRED));
        assertThatThrownBy(() -> service.block(SUBJECT, "   ", "10.0.0.1"))
                .isInstanceOf(ApiException.class);

        verify(accounts, never()).block(any(), any());
        verify(audit, never()).record(any(), any(), any(), any(), any());
    }

    /**
     * Everything blocking does is {@code auth}'s: it ends the sessions and publishes the event that
     * {@code coaching} reacts to. This module calls and records.
     */
    @Test
    void blockingDelegatesAndIsRecordedWithItsReason() {
        service.block(SUBJECT, "  spam  ", "10.0.0.1");

        verify(accounts).block(SUBJECT, "spam");
        verify(audit).record(AdminAction.BLOCK_ACCOUNT, "ACCOUNT", SUBJECT, "spam", "10.0.0.1");
    }

    @Test
    @DisplayName("An administrator cannot block their own account")
    void blockingYourselfIsRefused() {
        when(accounts.findById(ADMIN)).thenReturn(Optional.of(new AccountSummary(
                ADMIN, "admin@example.test", true, Set.of(ApplicationRole.ADMIN), AccountState.ACTIVE)));

        assertThatThrownBy(() -> service.block(ADMIN, "because", "10.0.0.1"))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.code())
                                .isEqualTo(ErrorCode.ADMIN_SELF_ACTION_NOT_ALLOWED));

        verify(accounts, never()).block(any(), any());
    }

    @Test
    void unblockingDelegatesAndIsRecorded() {
        service.unblock(SUBJECT, "10.0.0.1");

        verify(accounts).unblock(SUBJECT);
        verify(audit).record(AdminAction.UNBLOCK_ACCOUNT, "ACCOUNT", SUBJECT, null, "10.0.0.1");
    }

    @Test
    void grantingAndRevokingTheTrainerRoleAreRecorded() {
        service.grantTrainerRole(SUBJECT, "10.0.0.1");
        service.revokeTrainerRole(SUBJECT, "10.0.0.1");

        verify(accounts).grantTrainerRole(SUBJECT);
        verify(accounts).revokeTrainerRole(SUBJECT);
        verify(audit).record(AdminAction.GRANT_TRAINER_ROLE, "ACCOUNT", SUBJECT, null, "10.0.0.1");
        verify(audit).record(AdminAction.REVOKE_TRAINER_ROLE, "ACCOUNT", SUBJECT, null, "10.0.0.1");
    }

    @Test
    void cancellingADeletionDelegatesAndIsRecorded() {
        service.cancelDeletion(SUBJECT, "10.0.0.1");

        verify(accounts).cancelDeletion(SUBJECT);
        verify(audit).record(AdminAction.CANCEL_ACCOUNT_DELETION, "ACCOUNT", SUBJECT, null, "10.0.0.1");
    }

    @Test
    void anAccountThatDoesNotExistIsAFourOhFourRatherThanAnAction() {
        UUID missing = UUID.randomUUID();
        when(accounts.findById(missing)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.unblock(missing, null))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.code()).isEqualTo(ErrorCode.ADMIN_ACCOUNT_NOT_FOUND));
        verify(accounts, never()).unblock(any());
    }

    /** docs/13 §13.1: counts, and only counts. */
    @Test
    void theCardCarriesCountsRatherThanContent() {
        when(accounts.findAccount(SUBJECT)).thenReturn(Optional.of(new AccountRecord(
                SUBJECT, "ada@example.test", true, Set.of(ApplicationRole.TRAINER),
                AccountState.ACTIVE, NOW, NOW, null)));
        when(users.findUsers(Set.of(SUBJECT)))
                .thenReturn(Map.of(SUBJECT, new UserSummary(SUBJECT, "Ада", null)));
        when(workouts.countWorkoutsOf(SUBJECT)).thenReturn(42L);
        when(coaching.activeClientsOf(SUBJECT)).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
        when(coaching.hasActiveTrainer(SUBJECT)).thenReturn(false);

        AdminAccountCard card = service.card(SUBJECT);

        assertThat(card.workoutCount()).isEqualTo(42L);
        assertThat(card.clientCount()).isEqualTo(2L);
        assertThat(card.hasTrainer()).isFalse();
        assertThat(card.displayName()).isEqualTo("Ада");
    }

    /**
     * The name half of the search is resolved by {@code user} and handed to {@code auth} as
     * identifiers, so neither module reads the other's tables.
     */
    @Test
    void aSearchTermIsMatchedAgainstBothAddressesAndNames() {
        UUID matchedByName = UUID.randomUUID();
        when(users.findIdsByNameContaining(eq("ада"), anyLimit())).thenReturn(List.of(matchedByName));
        when(accounts.searchAccounts(any(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        service.list(new AdminAccountQuery("ада", null, null, null, null, null),
                org.springframework.data.domain.PageRequest.of(0, 20));

        verify(accounts).searchAccounts(
                org.mockito.ArgumentMatchers.argThat(query ->
                        "ада".equals(query.emailFragment())
                                && query.userIds() != null
                                && query.userIds().contains(matchedByName)),
                any());
    }

    private static int anyLimit() {
        return org.mockito.ArgumentMatchers.anyInt();
    }
}
