package com.fitness.plan.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.plan.internal.repository.PlanStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1: when an account is finally erased, {@code plan} removes its own data and nothing
 * else. {@code auth} does not reach into this schema; it announces, and this reacts.
 *
 * <p>Deletion is keyed on the <em>owner</em>. A trainer who leaves takes their own templates with
 * them, but the programmes they wrote for clients belong to those clients and stay — they were handed
 * over when the collaboration ended (docs/09 §9.3), and deleting them here would take a client's
 * training plan away because somebody else closed their account.
 *
 * <p>Idempotent: a second delivery of the same event finds nothing left to remove.
 */
@Slf4j
@Component("planAccountDeletedListener")
@RequiredArgsConstructor
class AccountDeletedListener {

    private final PlanStore store;

    @ApplicationModuleListener
    void on(AccountDeleted event) {
        int removed = store.deleteAllOwnedBy(event.userId());
        if (removed > 0) {
            log.info("Removed {} programme(s) owned by erased account {}", removed, event.userId());
        }
    }
}
