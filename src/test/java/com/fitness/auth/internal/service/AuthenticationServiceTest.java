package com.fitness.auth.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.IssuedTokenPair;
import com.fitness.auth.internal.token.RefreshTokenService;
import com.fitness.shared.error.ForbiddenException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Login. The point of most of these cases is that the answer must not vary: an unknown address, a
 * wrong password and a rate-limited attempt are indistinguishable to the caller.
 */
class AuthenticationServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");
    private static final String EMAIL = "member@example.test";
    private static final String PASSWORD = "correct horse battery staple";

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(
            "bcrypt", java.util.Map.of("bcrypt", new BCryptPasswordEncoder(4)));
    private final LoginAttemptGuard attempts =
            new LoginAttemptGuard(Clock.fixed(NOW, ZoneOffset.UTC));
    private final AuthenticationService service =
            new AuthenticationService(accounts, passwordEncoder, refreshTokens, attempts);

    @Test
    void unknownAddressAndWrongPasswordFailIdentically() {
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account()));
        when(accounts.findByEmail("nobody@example.test")).thenReturn(Optional.empty());

        Throwable wrongPassword = catchLogin(EMAIL, "not the password at all");
        Throwable unknownAddress = catchLogin("nobody@example.test", PASSWORD);

        assertThat(wrongPassword).isInstanceOf(BadCredentialsException.class);
        assertThat(unknownAddress).isInstanceOf(BadCredentialsException.class);
        assertThat(unknownAddress.getMessage()).isEqualTo(wrongPassword.getMessage());
        assertThat(wrongPassword.getMessage()).isEqualTo(AuthErrors.INVALID_CREDENTIALS_MESSAGE);
        verify(refreshTokens, never()).startSession(any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void correctCredentialsStartASession() {
        Account account = account();
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        IssuedTokenPair pair = new IssuedTokenPair(
                "access", Duration.ofMinutes(15), "refresh", Duration.ofDays(30), UUID.randomUUID());
        when(refreshTokens.startSession(any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(pair);

        assertThat(service.login(EMAIL, PASSWORD, "127.0.0.1", "JUnit")).isSameAs(pair);
    }

    @Test
    void aBlockedAccountCannotLogInEvenWithTheRightPassword() {
        Account account = account();
        account.block("Repeated abuse", NOW);
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD, null, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("blocked");
        verify(refreshTokens, never()).startSession(any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void anAccountAwaitingVerificationCanStillLogIn() {
        Account account = Account.register(
                UUID.randomUUID(), EMAIL, passwordEncoder.encode(PASSWORD), false, NOW);
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(refreshTokens.startSession(any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(new IssuedTokenPair(
                        "access", Duration.ofMinutes(15), "refresh", Duration.ofDays(30), UUID.randomUUID()));

        assertThat(service.login(EMAIL, PASSWORD, null, null)).isNotNull();
    }

    @Test
    void lockoutAnswersExactlyLikeAWrongPassword() {
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account()));
        for (int attempt = 0; attempt < LoginAttemptGuard.MAX_ACCOUNT_FAILURES; attempt++) {
            catchLogin(EMAIL, "wrong password value");
        }

        Throwable lockedOut = catchLogin(EMAIL, PASSWORD);

        assertThat(lockedOut)
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(AuthErrors.INVALID_CREDENTIALS_MESSAGE);
        verify(refreshTokens, never()).startSession(any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void aMalformedAddressFailsLikeAnUnknownOne() {
        Throwable malformed = catchLogin("not-an-address", PASSWORD);

        assertThat(malformed)
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(AuthErrors.INVALID_CREDENTIALS_MESSAGE);
    }

    private Account account() {
        return Account.register(UUID.randomUUID(), EMAIL, passwordEncoder.encode(PASSWORD), true, NOW);
    }

    private Throwable catchLogin(String email, String password) {
        try {
            service.login(email, password, "203.0.113.9", "JUnit");
            throw new AssertionError("Login was expected to fail");
        } catch (RuntimeException exception) {
            return exception;
        }
    }
}
