package com.fitness.workout.internal.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountDeletedListenerTest {

    private static final Instant NOW = Instant.parse("2026-08-17T10:00:00Z");

    @Test
    void removesEverySessionAndPersonalRecordOfTheErasedAccount() {
        WorkoutStore store = mock(WorkoutStore.class);
        UUID userId = UUID.randomUUID();
        when(store.deleteAllOfUser(userId)).thenReturn(12);

        new AccountDeletedListener(store).on(new AccountDeleted(UUID.randomUUID(), userId, NOW));

        verify(store).deleteAllOfUser(userId);
    }

    @Test
    void isIdempotentAcrossRedelivery() {
        WorkoutStore store = mock(WorkoutStore.class);
        UUID userId = UUID.randomUUID();
        when(store.deleteAllOfUser(userId)).thenReturn(12, 0);
        AccountDeleted event = new AccountDeleted(UUID.randomUUID(), userId, NOW);
        AccountDeletedListener listener = new AccountDeletedListener(store);

        listener.on(event);
        listener.on(event);

        verify(store, times(2)).deleteAllOfUser(userId);
    }
}
