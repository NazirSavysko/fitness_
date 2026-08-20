package com.fitness.notification.internal.service;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountSummary;
import com.fitness.auth.api.AuthFacade;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.template.TemplateCatalog;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Who this email is for, and whether it should exist at all.
 *
 * <p>docs/52 §10 lists the addresses nothing goes to, and each of them is a real failure mode rather
 * than tidiness:
 *
 * <ul>
 *   <li>a <strong>deleted</strong> account — the address may have been recycled, and the person it
 *       belongs to now is not the person the message is about;
 *   <li>an account <strong>on its way out</strong>, except for the message about the deletion itself
 *       — somebody who asked to leave should not keep hearing from us;
 *   <li>an <strong>unverified</strong> address, except for the verification email — nobody has
 *       proved that address belongs to whoever typed it, so sending anything else to it, a password
 *       reset most of all, would be handing an account to whoever typed it.
 * </ul>
 *
 * <p>A <strong>blocked</strong> account is not on the list. It receives the notice that it was
 * blocked, which is the one message it needs most (docs/13 §13.4: the person is owed the reason).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecipientResolver {

    /** The only message an account already on its way out still receives. */
    private static final Set<NotificationType> SURVIVES_DELETION_REQUEST =
            Set.of(NotificationType.ACCOUNT_DELETION_SCHEDULED);

    /** The only message that goes to an address nobody has confirmed. */
    private static final Set<NotificationType> SURVIVES_UNVERIFIED_ADDRESS =
            Set.of(NotificationType.ACCOUNT_VERIFICATION);

    private final AuthFacade accounts;
    private final UserFacade users;

    public Optional<Recipient> resolve(
            NotificationType type, UUID userId, @Nullable String addressOverride) {
        Optional<AccountSummary> found = accounts.findById(userId);
        if (found.isEmpty()) {
            log.debug("No {} notification for {}: the account does not exist", type, userId);
            return Optional.empty();
        }
        AccountSummary account = found.get();
        if (!isReachable(type, account)) {
            return Optional.empty();
        }
        String address = addressOverride == null || addressOverride.isBlank()
                ? account.email()
                : addressOverride;
        return Optional.of(new Recipient(userId, address, displayName(userId, address), language(userId)));
    }

    private boolean isReachable(NotificationType type, AccountSummary account) {
        switch (account.status()) {
            case DELETED -> {
                log.debug("No {} notification for {}: the account was deleted", type, account.id());
                return false;
            }
            case DELETION_REQUESTED -> {
                if (!SURVIVES_DELETION_REQUEST.contains(type)) {
                    log.debug("No {} notification for {}: the account is being deleted",
                            type, account.id());
                    return false;
                }
            }
            case PENDING_VERIFICATION, ACTIVE, BLOCKED -> { }
        }
        if (!account.emailVerified() && !SURVIVES_UNVERIFIED_ADDRESS.contains(type)) {
            log.debug("No {} notification for {}: the address is not verified", type, account.id());
            return false;
        }
        return true;
    }

    /**
     * The language of the recipient's settings, or the default when they have none yet.
     *
     * <p>They may well have none: the verification email is sent seconds after registration and the
     * profile that {@code AccountRegistered} creates is written by a listener of its own.
     */
    private String language(UUID userId) {
        return users.preferredLanguage(userId).orElse(TemplateCatalog.DEFAULT_LANGUAGE);
    }

    /**
     * What to call them. Falls back to the local part of their own address, which is the least
     * strange thing to read in an email addressed to yourself.
     */
    private String displayName(UUID userId, String address) {
        UserSummary summary = users.findUsers(Set.of(userId)).get(userId);
        String name = summary == null ? null : summary.displayName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        int at = address.indexOf('@');
        return at > 0 ? address.substring(0, at) : address;
    }
}
