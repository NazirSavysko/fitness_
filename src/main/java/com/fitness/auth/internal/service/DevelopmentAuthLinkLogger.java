package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.api.event.PasswordResetRequested;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Stands in for the {@code notification} module until it exists: the links that would be emailed
 * are written to the console instead.
 *
 * <p>Development profiles only, and it is a plain listener rather than an application-module
 * listener on purpose — a module listener would persist the event, and with it the raw token,
 * into the event publication table.
 */
@Slf4j
@Component
@Profile({"local", "dev"})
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
