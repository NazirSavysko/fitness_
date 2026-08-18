package com.fitness.user.internal.service;

import com.fitness.auth.api.event.AccountRegistered;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/27 §27.10: {@code user} creates the profile in reaction to {@code AccountRegistered}, not
 * inside the registration transaction. {@code auth} sits at level 0 and must not know that profiles
 * exist at all, so it publishes and this module reacts.
 *
 * <p>The provisioning itself is idempotent, and deliberately still reachable from
 * {@link UserProvisioningService#ensureProvisioned}. Those two facts are the same fact: an event
 * that is lost, or an account that predates this listener, must not leave a person unable to save
 * their weight. The listener is what makes the documented behaviour true; the lazy call is the net
 * underneath it, and because provisioning is idempotent the two cannot disagree.
 *
 * <p>The bean name is given explicitly for the reason recorded on
 * {@code userAccountDeletedListener}: simple names collide across modules during scanning, and two
 * beans colliding on name once stopped this application from starting (docs/31 decision 60).
 */
@Component("userAccountRegisteredListener")
public class AccountRegisteredListener {

    private final UserProvisioningService provisioningService;

    public AccountRegisteredListener(UserProvisioningService provisioningService) {
        this.provisioningService = provisioningService;
    }

    @ApplicationModuleListener
    public void on(AccountRegistered event) {
        provisioningService.ensureProvisioned(event.accountId());
    }
}
