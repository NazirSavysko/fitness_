package com.fitness.plan.internal.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.plan.internal.repository.PlanStore;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountDeletedListenerTest {

    private static final Instant NOW = Instant.parse("2026-08-17T10:00:00Z");

    @Test
    void removesEveryProgrammeTheErasedAccountOwned() {
        PlanStore store = mock(PlanStore.class);
        UUID userId = UUID.randomUUID();
        when(store.deleteAllOwnedBy(userId)).thenReturn(3);

        new AccountDeletedListener(store).on(new AccountDeleted(UUID.randomUUID(), userId, NOW));

        verify(store).deleteAllOwnedBy(userId);
    }

    /** A redelivered event must be harmless: nothing is left to remove and nothing else is touched. */
    @Test
    void isIdempotentAcrossRedelivery() {
        PlanStore store = mock(PlanStore.class);
        UUID userId = UUID.randomUUID();
        when(store.deleteAllOwnedBy(userId)).thenReturn(2, 0);
        AccountDeleted event = new AccountDeleted(UUID.randomUUID(), userId, NOW);
        AccountDeletedListener listener = new AccountDeletedListener(store);

        listener.on(event);
        listener.on(event);

        verify(store, times(2)).deleteAllOwnedBy(userId);
    }
}
