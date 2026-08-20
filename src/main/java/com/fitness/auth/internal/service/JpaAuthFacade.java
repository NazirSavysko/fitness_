package com.fitness.auth.internal.service;

import com.fitness.auth.api.AccountQuery;
import com.fitness.auth.api.AccountRecord;
import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountStatistics;
import com.fitness.auth.api.AccountSummary;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.auth.api.event.AccountBlocked;
import com.fitness.auth.api.event.AccountUnblocked;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JpaAuthFacade implements AuthFacade {

    private final AccountRepository accounts;
    private final AccountDeletionService deletions;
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

    /** Delegates: the transition and its rules live where the account does. */
    @Override
    public void cancelDeletion(UUID accountId) {
        deletions.cancelDeletion(accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountRecord> findAccount(UUID accountId) {
        return accounts.findById(accountId)
                .map(account -> toRecord(account, lastLoginOf(List.of(accountId)).get(accountId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AccountRecord> searchAccounts(AccountQuery query, Pageable pageable) {
        Page<Account> page = accounts.search(
                query.emailFragment(),
                query.userIds(),
                query.role(),
                query.status() == null ? null : AccountStatus.valueOf(query.status().name()),
                query.registeredFrom(),
                query.registeredTo(),
                query.activeSince(),
                pageable);
        Map<UUID, Instant> lastLogins =
                lastLoginOf(page.getContent().stream().map(Account::getId).toList());
        return page.map(account -> toRecord(account, lastLogins.get(account.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public AccountStatistics statistics(Instant activeSince7Days, Instant activeSince30Days) {
        Map<ApplicationRole, Long> byRole = new EnumMap<>(ApplicationRole.class);
        for (Object[] row : accounts.countByRole()) {
            byRole.put((ApplicationRole) row[0], (Long) row[1]);
        }
        Map<AccountState, Long> byStatus = new EnumMap<>(AccountState.class);
        for (Object[] row : accounts.countByStatus()) {
            byStatus.put(AccountState.valueOf(((AccountStatus) row[0]).name()), (Long) row[1]);
        }
        return new AccountStatistics(
                accounts.count(),
                byRole,
                byStatus,
                accounts.countActiveSince(activeSince7Days),
                accounts.countActiveSince(activeSince30Days));
    }

    private Map<UUID, Instant> lastLoginOf(List<UUID> accountIds) {
        if (accountIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Instant> lastLogins = new HashMap<>();
        for (Object[] row : accounts.lastLoginOf(accountIds)) {
            lastLogins.put((UUID) row[0], (Instant) row[1]);
        }
        return lastLogins;
    }

    private static AccountRecord toRecord(Account account, @Nullable Instant lastLoginAt) {
        return new AccountRecord(
                account.getId(),
                account.getEmail(),
                account.isEmailVerified(),
                account.roles(),
                AccountState.valueOf(account.getStatus().name()),
                account.getCreatedAt(),
                lastLoginAt,
                account.getBlockedReason());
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
