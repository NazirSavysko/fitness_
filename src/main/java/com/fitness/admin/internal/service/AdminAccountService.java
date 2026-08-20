package com.fitness.admin.internal.service;

import com.fitness.admin.internal.domain.AdminAction;
import com.fitness.auth.api.AccountQuery;
import com.fitness.auth.api.AccountRecord;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import com.fitness.workout.api.WorkoutFacade;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything an administrator may do to an account (docs/13 §13.1), and nothing more.
 *
 * <p>This class performs almost none of it. Blocking is {@code auth}'s: it ends the sessions and
 * publishes {@code AccountBlocked}, {@code coaching} suspends the relationships in reaction, and
 * this module never learns that collaborations exist (docs/21 §21.2). The same is true of the role
 * changes and of cancelling a deletion. What is added here is the refusals — a mandatory reason, and
 * no administrator acting on themselves — and the audit entry, written in the same transaction as
 * the action.
 *
 * <p>Note what is <em>absent</em>: there is no method that returns a token, assumes an identity, or
 * grants {@code ADMIN}. docs/13 §13.5 grants that role by hand outside the application, and docs/13
 * §13.2 forbids acting on somebody's behalf. Neither is a flag that happens to be off.
 */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    /** How many name matches are fed back into the account filter. A search, not an export. */
    private static final int NAME_MATCH_LIMIT = 200;

    private final AuthFacade accounts;
    private final UserFacade users;
    private final WorkoutFacade workouts;
    private final CoachingFacade coaching;
    private final CurrentUserProvider currentUsers;
    private final AdminAuditLog audit;

    @Transactional(readOnly = true)
    public Page<AdminAccountListItem> list(AdminAccountQuery query, Pageable pageable) {
        Page<AccountRecord> page = accounts.searchAccounts(toAccountQuery(query), pageable);
        Map<UUID, UserSummary> profiles = users.findUsers(
                page.getContent().stream().map(AccountRecord::id).collect(java.util.stream.Collectors.toSet()));
        return page.map(account -> new AdminAccountListItem(
                account.id(),
                account.email(),
                displayName(profiles, account.id()),
                account.emailVerified(),
                account.roles(),
                account.status(),
                account.registeredAt(),
                account.lastLoginAt()));
    }

    @Transactional(readOnly = true)
    public AdminAccountCard card(UUID accountId) {
        AccountRecord account = accounts.findAccount(accountId)
                .orElseThrow(AdminErrors::accountNotFound);
        boolean trainer = account.roles().contains(ApplicationRole.TRAINER);
        return new AdminAccountCard(
                account.id(),
                account.email(),
                displayName(users.findUsers(Set.of(accountId)), accountId),
                account.emailVerified(),
                account.roles(),
                account.status(),
                account.blockedReason(),
                account.registeredAt(),
                account.lastLoginAt(),
                workouts.countWorkoutsOf(accountId),
                trainer ? coaching.activeClientsOf(accountId).size() : 0L,
                coaching.hasActiveTrainer(accountId));
    }

    /**
     * docs/13 §13.4. The reason is mandatory, it is written to the log, and {@code auth} keeps it on
     * the account so the person reads it when they try to sign in.
     */
    @Transactional
    public void block(UUID accountId, @Nullable String reason, @Nullable String ipAddress) {
        String given = requireReason(reason);
        requireExists(accountId);
        requireNotSelf(accountId, "block");
        accounts.block(accountId, given);
        audit.record(AdminAction.BLOCK_ACCOUNT, "ACCOUNT", accountId, given, ipAddress);
    }

    @Transactional
    public void unblock(UUID accountId, @Nullable String ipAddress) {
        requireExists(accountId);
        accounts.unblock(accountId);
        audit.record(AdminAction.UNBLOCK_ACCOUNT, "ACCOUNT", accountId, null, ipAddress);
    }

    @Transactional
    public void grantTrainerRole(UUID accountId, @Nullable String ipAddress) {
        requireExists(accountId);
        accounts.grantTrainerRole(accountId);
        audit.record(AdminAction.GRANT_TRAINER_ROLE, "ACCOUNT", accountId, null, ipAddress);
    }

    @Transactional
    public void revokeTrainerRole(UUID accountId, @Nullable String ipAddress) {
        requireExists(accountId);
        requireNotSelf(accountId, "revoke a role from");
        accounts.revokeTrainerRole(accountId);
        audit.record(AdminAction.REVOKE_TRAINER_ROLE, "ACCOUNT", accountId, null, ipAddress);
    }

    /** docs/03 §3.2: somebody changed their mind inside the grace period and asked for help. */
    @Transactional
    public void cancelDeletion(UUID accountId, @Nullable String ipAddress) {
        requireExists(accountId);
        accounts.cancelDeletion(accountId);
        audit.record(AdminAction.CANCEL_ACCOUNT_DELETION, "ACCOUNT", accountId, null, ipAddress);
    }

    /**
     * Turns one search box into the two things {@code auth} understands.
     *
     * <p>The text may be part of an address or part of a name. Addresses live in {@code auth} and
     * names live in {@code user}, so the name half is resolved to identifiers here and handed over —
     * which is what keeps this a search rather than a join across two schemas.
     */
    private AccountQuery toAccountQuery(AdminAccountQuery query) {
        List<UUID> byName = query.search() == null || query.search().isBlank()
                ? List.of()
                : users.findIdsByNameContaining(query.search(), NAME_MATCH_LIMIT);
        return new AccountQuery(
                query.search(),
                byName.isEmpty() ? null : Set.copyOf(byName),
                query.role(),
                query.status(),
                query.registeredFrom(),
                query.registeredTo(),
                query.activeSince());
    }

    private void requireExists(UUID accountId) {
        if (accounts.findById(accountId).isEmpty()) {
            throw AdminErrors.accountNotFound();
        }
    }

    private void requireNotSelf(UUID accountId, String action) {
        if (accountId.equals(currentUsers.requireCurrentUser().userId())) {
            throw AdminErrors.notOnYourself(action);
        }
    }

    private static String requireReason(@Nullable String reason) {
        if (reason == null || reason.isBlank()) {
            throw AdminErrors.reasonRequired();
        }
        return reason.strip();
    }

    private static @Nullable String displayName(Map<UUID, UserSummary> profiles, UUID userId) {
        UserSummary summary = profiles.get(userId);
        return summary == null ? null : summary.displayName();
    }
}
