package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.PasswordResetRequested;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.OneTimeTokenService;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Password change, reset request and reset.
 *
 * <p>A change keeps the session it was made from and ends the others; a reset ends every session,
 * because whoever asked for it may be recovering from a compromise.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final OneTimeTokenService oneTimeTokens;
    private final RefreshTokenService refreshTokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public void change(
            UUID accountId,
            String currentPassword,
            String newPassword,
            @Nullable UUID keptSessionId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            throw AuthErrors.invalidCredentials();
        }
        account.changePassword(passwordEncoder.encode(newPassword), clock.instant());
        accounts.save(account);
        if (keptSessionId == null) {
            refreshTokens.revokeAllSessions(accountId);
        } else {
            refreshTokens.revokeOtherSessions(accountId, keptSessionId);
        }
        log.info("Password changed for account {}", accountId);
    }

    /** Always succeeds from the caller's point of view, whether or not the address is registered. */
    @Transactional
    public void requestReset(String rawEmail) {
        Optional<Account> account = accounts.findByEmail(normalizeQuietly(rawEmail));
        if (account.isEmpty() || !account.get().canAuthenticate()) {
            return;
        }
        oneTimeTokens.issue(account.get().getId(), OneTimeTokenPurpose.PASSWORD_RESET)
                .ifPresent(token -> events.publishEvent(new PasswordResetRequested(
                        UUID.randomUUID(),
                        account.get().getId(),
                        account.get().getEmail(),
                        token,
                        clock.instant())));
    }

    @Transactional
    public void reset(String rawToken, String newPassword) {
        UUID accountId = oneTimeTokens.redeem(rawToken, OneTimeTokenPurpose.PASSWORD_RESET)
                .orElseThrow(AuthErrors::invalidLink);
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::invalidLink);
        account.changePassword(passwordEncoder.encode(newPassword), clock.instant());
        accounts.save(account);
        refreshTokens.revokeAllSessions(accountId);
        log.info("Password reset completed for account {}", accountId);
    }

    private static String normalizeQuietly(String rawEmail) {
        try {
            return Account.normalizeEmail(rawEmail);
        } catch (IllegalArgumentException exception) {
            return rawEmail.strip().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
