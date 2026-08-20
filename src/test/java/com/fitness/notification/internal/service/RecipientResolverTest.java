package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountSummary;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/52 §10: the addresses nothing is sent to, and the one that is sent to anyway. */
class RecipientResolverTest {

    private static final UUID USER = UUID.randomUUID();

    private final AuthFacade accounts = mock(AuthFacade.class);
    private final UserFacade users = mock(UserFacade.class);
    private final RecipientResolver resolver = new RecipientResolver(accounts, users);

    @BeforeEach
    void profileExists() {
        when(users.preferredLanguage(USER)).thenReturn(Optional.of("ru"));
        when(users.findUsers(Set.of(USER))).thenReturn(Map.of(USER, new UserSummary(USER, "Ада", null)));
    }

    @Test
    void aReachableAccountResolvesWithItsAddressNameAndLanguage() {
        account(AccountState.ACTIVE, true);

        assertThat(resolver.resolve(NotificationType.PLAN_ASSIGNED, USER, null))
                .get()
                .satisfies(recipient -> {
                    assertThat(recipient.email()).isEqualTo("ada@example.test");
                    assertThat(recipient.displayName()).isEqualTo("Ада");
                    assertThat(recipient.language()).isEqualTo("ru");
                });
    }

    @Test
    @DisplayName("Nothing is sent to a deleted account: the address may belong to somebody else now")
    void aDeletedAccountIsSkipped() {
        account(AccountState.DELETED, true);

        assertThat(resolver.resolve(NotificationType.ACCOUNT_BLOCKED, USER, null)).isEmpty();
    }

    @Test
    void anAccountOnItsWayOutOnlyHearsAboutTheDeletion() {
        account(AccountState.DELETION_REQUESTED, true);

        assertThat(resolver.resolve(NotificationType.MESSAGE_RECEIVED, USER, null)).isEmpty();
        assertThat(resolver.resolve(NotificationType.ACCOUNT_DELETION_SCHEDULED, USER, null)).isPresent();
    }

    /**
     * The important one. Nobody has proved the address belongs to whoever typed it, so a password
     * reset to it would hand the account to whoever typed it.
     */
    @Test
    void anUnverifiedAddressOnlyReceivesTheVerificationEmail() {
        account(AccountState.PENDING_VERIFICATION, false);

        assertThat(resolver.resolve(NotificationType.PASSWORD_RESET, USER, null)).isEmpty();
        assertThat(resolver.resolve(NotificationType.ACCOUNT_VERIFICATION, USER, null)).isPresent();
    }

    /** docs/13 §13.4: the blocked person is owed the reason, so this is the one they must get. */
    @Test
    void aBlockedAccountReceivesTheBlockNotification() {
        account(AccountState.BLOCKED, true);

        assertThat(resolver.resolve(NotificationType.ACCOUNT_BLOCKED, USER, null)).isPresent();
    }

    @Test
    void anAccountThatDoesNotExistIsSkipped() {
        when(accounts.findById(any())).thenReturn(Optional.empty());

        assertThat(resolver.resolve(NotificationType.ACCOUNT_BLOCKED, USER, null)).isEmpty();
    }

    /** The verification email is addressed to the address in the event, not to the account. */
    @Test
    void anAddressOverrideWins() {
        account(AccountState.PENDING_VERIFICATION, false);

        assertThat(resolver.resolve(NotificationType.ACCOUNT_VERIFICATION, USER, "new@example.test"))
                .get()
                .extracting(Recipient::email)
                .isEqualTo("new@example.test");
    }

    /** A registration email goes out before the profile listener has written a settings row. */
    @Test
    void aMissingProfileFallsBackToTheDefaultLanguageAndTheLocalPart() {
        account(AccountState.PENDING_VERIFICATION, false);
        when(users.preferredLanguage(USER)).thenReturn(Optional.empty());
        when(users.findUsers(Set.of(USER))).thenReturn(Map.of());

        assertThat(resolver.resolve(NotificationType.ACCOUNT_VERIFICATION, USER, null))
                .get()
                .satisfies(recipient -> {
                    assertThat(recipient.language()).isEqualTo("en");
                    assertThat(recipient.displayName()).isEqualTo("ada");
                });
    }

    private void account(AccountState status, boolean emailVerified) {
        when(accounts.findById(USER)).thenReturn(Optional.of(new AccountSummary(
                USER, "ada@example.test", emailVerified, Set.of(ApplicationRole.USER), status)));
    }
}
