package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.api.event.PasswordResetRequested;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * The same links that now go out by email, also written to the console.
 *
 * <p>It used to stand in for the {@code notification} module. That module exists now and the emails
 * are real (docs/52 §7), so this is no longer how anybody verifies an address — it is kept because
 * it is genuinely useful on a laptop with no Mailpit running, and for exactly that reason it is
 * restricted to {@code dev}. It is off under {@code test} and cannot be switched on under
 * {@code prod}: a verification token in a log file is a verification token in a log aggregator.
 *
 * <p>Still a plain listener rather than an application-module listener, on purpose — a module
 * listener would persist the event, and with it the raw token, into the event publication table.
 */
@Slf4j
@Component
@Profile("dev")
class DevelopmentAuthLinkLogger {

    @EventListener
    void onAccountRegistered(AccountRegistered event) {
        if (event.verificationToken().isBlank()) {
            return;
        }
        log.info("""

                ==================== EMAIL VERIFICATION ====================
                account: {}
                address: {}
                token:   {}
                verify:  POST /api/v1/auth/verify-email  {{"token": "{}"}}
                ============================================================""",
                event.accountId(), event.email(), event.verificationToken(), event.verificationToken());
    }

    @EventListener
    void onPasswordResetRequested(PasswordResetRequested event) {
        log.info("""

                ====================== PASSWORD RESET ======================
                account: {}
                address: {}
                token:   {}
                reset:   POST /api/v1/auth/password/reset  {{"token": "...", "newPassword": "..."}}
                ============================================================""",
                event.accountId(), event.email(), event.resetToken());
    }
}
