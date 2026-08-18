package com.fitness.user.internal.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.fitness.auth.api.event.AccountRegistered;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * docs/27 §27.10. The profile is created in reaction to {@code AccountRegistered}. Before this
 * listener existed the document said one thing and the code did another — provisioning happened
 * lazily, on first profile access — and the checklist had ticked the documented version.
 */
class AccountRegisteredListenerTest {

    private final UserProvisioningService provisioning = mock(UserProvisioningService.class);
    private final AccountRegisteredListener listener = new AccountRegisteredListener(provisioning);

    @Test
    @DisplayName("Registering an account provisions that account's profile")
    void provisionsTheProfileOfTheRegisteredAccount() {
        UUID accountId = UUID.randomUUID();

        listener.on(new AccountRegistered(
                UUID.randomUUID(),
                accountId,
                "member@example.test",
                "verification-token",
                Instant.parse("2026-08-14T12:00:00Z")));

        verify(provisioning).ensureProvisioned(accountId);
        verifyNoMoreInteractions(provisioning);
    }

    /**
     * The event carries the account it is about. Reading the current user here instead would
     * provision whoever happened to be on the thread, which during registration is nobody.
     */
    @Test
    @DisplayName("The account comes from the event, never from the current security context")
    void doesNotConsultTheCurrentUser() {
        listener.on(new AccountRegistered(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "member@example.test",
                "verification-token",
                Instant.parse("2026-08-14T12:00:00Z")));

        verify(provisioning, org.mockito.Mockito.never()).ensureCurrentUserProvisioned();
    }
}
