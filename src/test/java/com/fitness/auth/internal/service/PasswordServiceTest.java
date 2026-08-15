package com.fitness.auth.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.event.PasswordResetRequested;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.OneTimeTokenService;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * A password change keeps the session it was made from and ends the others; a reset ends every
 * session, because the person asking may be recovering an account somebody else can reach.
 */
class PasswordServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID CURRENT_SESSION = UUID.randomUUID();
    private static final String OLD_PASSWORD = "old but sufficiently long";
    private static final String NEW_PASSWORD = "new and sufficiently long";

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final OneTimeTokenService oneTimeTokens = mock(OneTimeTokenService.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(
            "bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(4)));
    private final PasswordService service = new PasswordService(
            accounts, passwordEncoder, oneTimeTokens, refreshTokens, events,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void changingThePasswordEndsEveryOtherSessionAndKeepsTheCurrentOne() {
        Account account = account();
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        service.change(ACCOUNT_ID, OLD_PASSWORD, NEW_PASSWORD, CURRENT_SESSION);

        verify(refreshTokens).revokeOtherSessions(ACCOUNT_ID, CURRENT_SESSION);
        verify(refreshTokens, never()).revokeAllSessions(any());
        assertThat(passwordEncoder.matches(NEW_PASSWORD, account.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, account.getPasswordHash())).isFalse();
    }

    @Test
    void changingThePasswordRequiresTheCurrentOne() {
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(account()));

        assertThatThrownBy(() -> service.change(ACCOUNT_ID, "not the old one", NEW_PASSWORD, CURRENT_SESSION))
                .isInstanceOf(BadCredentialsException.class);
        verify(refreshTokens, never()).revokeOtherSessions(any(), any());
    }

    @Test
    void resettingThePasswordEndsEverySession() {
        Account account = account();
        when(oneTimeTokens.redeem("reset-token", OneTimeTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(ACCOUNT_ID));
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));

        service.reset("reset-token", NEW_PASSWORD);

        verify(refreshTokens).revokeAllSessions(ACCOUNT_ID);
        verify(refreshTokens, never()).revokeOtherSessions(any(), any());
        assertThat(passwordEncoder.matches(NEW_PASSWORD, account.getPasswordHash())).isTrue();
    }

    @Test
    void aSpentOrUnknownResetLinkIsRefused() {
        when(oneTimeTokens.redeem(any(), eq(OneTimeTokenPurpose.PASSWORD_RESET)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reset("already-used", NEW_PASSWORD))
                .isInstanceOf(com.fitness.shared.error.BadRequestException.class);
        verify(accounts, never()).save(any());
    }

    @Test
    void requestingAResetForAnUnknownAddressPublishesNothingAndDoesNotFail() {
        when(accounts.findByEmail("nobody@example.test")).thenReturn(Optional.empty());

        service.requestReset("nobody@example.test");

        verify(events, never()).publishEvent(any(PasswordResetRequested.class));
        verify(oneTimeTokens, never()).issue(any(), any());
    }

    @Test
    void requestingAResetForAKnownAddressPublishesTheEventWithTheLink() {
        Account account = account();
        when(accounts.findByEmail(account.getEmail())).thenReturn(Optional.of(account));
        when(oneTimeTokens.issue(account.getId(), OneTimeTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of("reset-token"));

        service.requestReset(account.getEmail());

        verify(events).publishEvent(any(PasswordResetRequested.class));
    }

    private Account account() {
        return Account.register(
                ACCOUNT_ID, "member@example.test", passwordEncoder.encode(OLD_PASSWORD), true, NOW);
    }
}
