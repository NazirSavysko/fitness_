package com.fitness.auth.internal.service;

import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.IssuedTokenPair;
import com.fitness.auth.internal.token.RefreshOutcome;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login, refresh and logout. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptGuard attempts;

    @Transactional
    public IssuedTokenPair login(
            String rawEmail,
            String rawPassword,
            @Nullable String ipAddress,
            @Nullable String userAgent) {
        String email = normalizeQuietly(rawEmail);
        if (attempts.isBlocked(email, ipAddress)) {
            throw AuthErrors.tooManyAttempts();
        }
        Optional<Account> found = accounts.findByEmail(email);
        // The password is verified even when no account matched, so that a missing address and a
        // wrong password take the same time as well as returning the same answer.
        boolean passwordMatches = found
                .map(account -> passwordEncoder.matches(rawPassword, account.getPasswordHash()))
                .orElseGet(() -> {
                    passwordEncoder.matches(rawPassword, DUMMY_HASH);
                    return false;
                });
        if (!passwordMatches) {
            attempts.recordFailure(email, ipAddress);
            throw AuthErrors.invalidCredentials();
        }
        Account account = found.orElseThrow(AuthErrors::invalidCredentials);
        requireUsable(account);
        attempts.recordSuccess(email);
        return refreshTokens.startSession(
                account.getId(),
                account.getEmail(),
                account.isEmailVerified(),
                account.roles(),
                ipAddress,
                userAgent);
    }

    @Transactional
    public IssuedTokenPair refresh(String presentedToken) {
        UUID sessionAccountId = refreshTokens.sessionOf(presentedToken)
                .flatMap(refreshTokens::accountIdOfSession)
                .orElse(null);
        RefreshTokenService.AccountView view = sessionAccountId == null
                ? UNKNOWN_ACCOUNT
                : accounts.findById(sessionAccountId).map(AuthenticationService::toView).orElse(UNKNOWN_ACCOUNT);

        RefreshOutcome outcome = refreshTokens.rotate(presentedToken, view);
        return switch (outcome) {
            case RefreshOutcome.Rotated rotated -> rotated.tokens();
            case RefreshOutcome.Reused reused -> {
                log.warn("Refresh token replay detected; session {} was revoked", reused.sessionId());
                throw AuthErrors.invalidCredentials();
            }
            case RefreshOutcome.Expired ignored -> throw AuthErrors.invalidCredentials();
            case RefreshOutcome.Unknown ignored -> throw AuthErrors.invalidCredentials();
            case RefreshOutcome.SessionRevoked ignored -> throw AuthErrors.invalidCredentials();
            case RefreshOutcome.AccountNotAllowed notAllowed ->
                    throw notAllowed.reason() == null
                            ? AuthErrors.notAllowed()
                            : AuthErrors.blocked(notAllowed.reason());
        };
    }

    @Transactional
    public void logout(String presentedToken) {
        refreshTokens.sessionOf(presentedToken).ifPresent(refreshTokens::revokeSession);
    }

    @Transactional
    public void logoutEverywhere(UUID accountId) {
        refreshTokens.revokeAllSessions(accountId);
    }

    private static void requireUsable(Account account) {
        if (account.canAuthenticate()) {
            return;
        }
        String reason = account.getBlockedReason();
        throw reason == null ? AuthErrors.notAllowed() : AuthErrors.blocked(reason);
    }

    private static RefreshTokenService.AccountView toView(Account account) {
        return new RefreshTokenService.AccountView(
                account.getId(),
                account.getEmail(),
                account.isEmailVerified(),
                account.roles(),
                account.canAuthenticate(),
                account.getBlockedReason());
    }

    private static String normalizeQuietly(String rawEmail) {
        try {
            return Account.normalizeEmail(rawEmail);
        } catch (IllegalArgumentException exception) {
            // A malformed address must fail exactly like an unknown one.
            return rawEmail.strip().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final RefreshTokenService.AccountView UNKNOWN_ACCOUNT =
            new RefreshTokenService.AccountView(
                    new UUID(0L, 0L), "", false, java.util.Set.of(), false, null);

    /** A valid BCrypt hash of a value nobody knows, used to keep the unknown-address path costly. */
    private static final String DUMMY_HASH =
            "{bcrypt}$2a$12$C6UzMDM.H6dfI/f/IKcEe.wSbcT1QLLGRTs8Uj3iEDDgOwZ0V5nq2";
}
