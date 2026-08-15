package com.fitness.auth.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountSummary;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.auth.api.event.AccountBlocked;
import com.fitness.auth.api.event.AccountUnblocked;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JpaAuthFacade implements AuthFacade {

    private final AccountRepository accounts;
    private final RefreshTokenService refreshTokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountSummary> findById(UUID accountId) {
        return accounts.findById(accountId).map(JpaAuthFacade::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasRole(UUID accountId, ApplicationRole role) {
        return accounts.findById(accountId)
                .map(account -> account.roles().contains(role))
                .orElse(false);
    }

    @Override
    @Transactional
    public void grantTrainerRole(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        account.grant(ApplicationRole.TRAINER, clock.instant());
        accounts.save(account);
    }

    @Override
    @Transactional
    public void revokeTrainerRole(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        account.revoke(ApplicationRole.TRAINER, clock.instant());
        accounts.save(account);
    }

    /** Blocking ends every session immediately; an access token cannot be recalled, so the
     *  fifteen-minute window of the current one is the price and the reason it is short. */
    @Override
    @Transactional
    public void block(UUID accountId, String reason) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        account.block(reason, clock.instant());
        accounts.save(account);
        refreshTokens.revokeAllSessions(accountId);
        events.publishEvent(new AccountBlocked(UUID.randomUUID(), accountId, reason, clock.instant()));
        log.info("Account {} was blocked", accountId);
    }

    @Override
    @Transactional
    public void unblock(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        account.unblock(clock.instant());
        accounts.save(account);
        events.publishEvent(new AccountUnblocked(UUID.randomUUID(), accountId, clock.instant()));
    }

    private static AccountSummary toSummary(Account account) {
        return new AccountSummary(
                account.getId(),
                account.getEmail(),
                account.isEmailVerified(),
                account.roles(),
                AccountState.valueOf(account.getStatus().name()));
    }
}
