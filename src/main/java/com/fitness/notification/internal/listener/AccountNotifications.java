package com.fitness.notification.internal.listener;

import com.fitness.auth.api.event.AccountBlocked;
import com.fitness.auth.api.event.AccountDeletionRequested;
import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.api.event.PasswordResetRequested;
import com.fitness.notification.internal.domain.NotificationPayload;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.EmailLinks;
import com.fitness.notification.internal.service.NotificationRequest;
import com.fitness.notification.internal.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The four notifications of docs/12 §12.1 that nobody can switch off, all of them announced by
 * {@code auth}.
 *
 * <p>This is what replaces the development shortcut of docs/27 §27.10: until this module existed,
 * the verification and reset links were written to the log and there was a flag that marked
 * addresses verified without asking. Both links are now real email.
 *
 * <p>Every listener here runs <strong>after the business transaction has committed</strong> — that
 * is what {@code @ApplicationModuleListener} means — and the event is persisted first, so a
 * restart between the commit and the send still produces the email. A registration is never rolled
 * back because an SMTP server was unreachable.
 */
@Component
@RequiredArgsConstructor
class AccountNotifications {

    private final NotificationService notifications;
    private final EmailLinks links;

    /**
     * The one email that goes to an address nobody has confirmed, addressed to the address in the
     * event rather than to the one on the account: they are the same thing at this moment, and
     * this is the message that proves it.
     */
    @ApplicationModuleListener
    void on(AccountRegistered event) {
        if (event.verificationToken().isBlank()) {
            return;
        }
        notifications.submit(NotificationRequest
                .to(event.accountId(), NotificationType.ACCOUNT_VERIFICATION, event.eventId())
                .with(NotificationPayload.EMAIL, event.email())
                .with(NotificationPayload.LINK, links.verifyEmail(event.verificationToken()))
                .at(event.email())
                .build());
    }

    /**
     * Keyed on the event rather than on the account: asking for a second reset link has to produce
     * a second email, or somebody who lost the first one can never get in.
     */
    @ApplicationModuleListener
    void on(PasswordResetRequested event) {
        notifications.submit(NotificationRequest
                .to(event.accountId(), NotificationType.PASSWORD_RESET, event.eventId())
                .with(NotificationPayload.EMAIL, event.email())
                .with(NotificationPayload.LINK, links.resetPassword(event.resetToken()))
                .at(event.email())
                .build());
    }

    /** docs/13 §13.4: the reason is not optional, and the person it is about is owed it. */
    @ApplicationModuleListener
    void on(AccountBlocked event) {
        notifications.submit(NotificationRequest
                .to(event.accountId(), NotificationType.ACCOUNT_BLOCKED, event.eventId())
                .with(NotificationPayload.REASON, event.reason())
                .build());
    }

    /** docs/03 §3.2: thirty days in which the decision can still be undone, and the date it ends. */
    @ApplicationModuleListener
    void on(AccountDeletionRequested event) {
        notifications.submit(NotificationRequest
                .to(event.accountId(), NotificationType.ACCOUNT_DELETION_SCHEDULED, event.eventId())
                .with(NotificationPayload.DEADLINE, Dates.day(event.erasesAt()))
                .build());
    }
}
