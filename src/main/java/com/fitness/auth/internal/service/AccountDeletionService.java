package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.auth.api.event.AccountDeletionRequested;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.AccountStatus;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Account deletion, in two steps thirty days apart (docs/03 §3.2, docs/21 §21.1).
 *
 * <p>Asking to be deleted takes effect immediately as far as signing in is concerned — the account
 * moves to {@code DELETION_REQUESTED}, every session is revoked, and {@code canAuthenticate} turns
 * false. What it does <em>not</em> do is destroy anything, because the whole point of the grace
 * period is that somebody who deletes an account in anger on Friday can get it back on Monday.
 *
 * <p>{@code auth} deletes nothing belonging to anybody else. It announces both steps and each module
 * removes its own data in reaction, which is the only arrangement that keeps a new module from
 * silently leaving a person's data behind (docs/21 §21.1).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    /** docs/03 §3.2. */
    public static final Duration GRACE_PERIOD = Duration.ofDays(30);

    private static final int BATCH_SIZE = 100;

    private final AccountRepository accounts;
    private final RefreshTokenService refreshTokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * Step one: the person asks. Sessions go immediately, and {@code coaching} ends their active
     * collaborations in reaction — a trainer should not keep reading the data of somebody who is
     * halfway out of the door.
     */
    @Transactional
    public Instant requestDeletion(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        Instant now = clock.instant();
        switch (account.getStatus()) {
            // docs/14 §14.1: an unverified account may leave too. Requiring a confirmation click
            // first would make the record permanent for anybody who never opened the email.
            case ACTIVE, PENDING_VERIFICATION -> { }
            case DELETION_REQUESTED -> throw AuthErrors.deletionNotAllowed(
                    "This account is already scheduled for deletion");
            case BLOCKED -> throw AuthErrors.deletionNotAllowed(
                    "A blocked account cannot be deleted until it is unblocked");
            case DELETED -> throw AuthErrors.accountNotFound();
        }
        account.requestDeletion(now);
        accounts.save(account);
        refreshTokens.revokeAllSessions(accountId);
        Instant erasesAt = now.plus(GRACE_PERIOD);
        events.publishEvent(new AccountDeletionRequested(UUID.randomUUID(), accountId, erasesAt, now));
        log.info("Account {} requested deletion; it will be erased after {} days",
                accountId, GRACE_PERIOD.toDays());
        return erasesAt;
    }

    /**
     * Step two, driven by the daily job of docs/21 §21.6: the grace period has run out and the data
     * really goes.
     *
     * <p>Idempotent by construction. Each account is finalised in its own transaction and the
     * transition out of {@code DELETION_REQUESTED} happens exactly once, so an account that a
     * previous run already finalised reports that nothing was done rather than publishing a second
     * {@code AccountDeleted} and asking every module to delete data that is already gone.
     */
    @Transactional
    public boolean finalizeDeletion(UUID accountId) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(GRACE_PERIOD);
        Optional<Account> candidate = accounts.findById(accountId)
                .filter(account -> account.isDeletableAt(cutoff));
        if (candidate.isEmpty()) {
            return false;
        }
        Account account = candidate.get();
        account.markDeleted(now);
        accounts.save(account);
        refreshTokens.revokeAllSessions(accountId);
        events.publishEvent(new AccountDeleted(UUID.randomUUID(), accountId, now));
        log.info("Account {} was erased after its grace period expired", accountId);
        return true;
    }

    /**
     * Undoes a request inside the grace period (docs/03 §3.2, docs/13 §13.1).
     *
     * <p>The account returns to the state it left, so an unverified person who changes their mind is
     * unverified again. Reached through an administrator, which is where docs/03 §3.2 puts it; the
     * endpoint belongs to {@code admin}.
     */
    @Transactional
    public void cancelDeletion(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::accountNotFound);
        if (account.getStatus() != AccountStatus.DELETION_REQUESTED) {
            throw AuthErrors.deletionNotAllowed("This account is not scheduled for deletion");
        }
        account.cancelDeletion(clock.instant());
        accounts.save(account);
        log.info("Deletion of account {} was cancelled", accountId);
    }

    /** The ids whose grace period has run out, oldest request first. */
    @Transactional(readOnly = true)
    public List<UUID> findAccountsDueForDeletion() {
        return accounts.findIdsAwaitingFinalDeletion(
                AccountStatus.DELETION_REQUESTED,
                clock.instant().minus(GRACE_PERIOD),
                PageRequest.ofSize(BATCH_SIZE));
    }
}
