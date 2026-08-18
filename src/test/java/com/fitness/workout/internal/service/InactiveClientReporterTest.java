package com.fitness.workout.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.coaching.api.ActiveCoaching;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.workout.api.event.ClientInactive;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * docs/21 §21.6 and §21.7. The sweep belongs to {@code workout} because {@code coaching} cannot see
 * training history from level 3 — so what is tested here is the direction of the question as much as
 * the arithmetic.
 */
class InactiveClientReporterTest {

    private static final Instant NOW = Instant.parse("2026-08-17T04:00:00Z");

    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final WorkoutStore store = mock(WorkoutStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private InactiveClientReporter reporter() {
        return new InactiveClientReporter(coaching, store, events, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void reportsAClientWhoHasNotTrainedForAWeek() {
        UUID trainer = UUID.randomUUID();
        UUID client = UUID.randomUUID();
        Instant lastTrained = NOW.minus(java.time.Duration.ofDays(9));
        when(coaching.activeRelations()).thenReturn(List.of(new ActiveCoaching(trainer, client)));
        when(store.lastWorkoutAt(List.of(client))).thenReturn(Map.of(client, lastTrained));

        assertThat(reporter().reportInactiveClients()).isEqualTo(1);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(ClientInactive.class, event -> {
            assertThat(event.trainerUserId()).isEqualTo(trainer);
            assertThat(event.clientUserId()).isEqualTo(client);
            assertThat(event.lastWorkoutAt()).isEqualTo(lastTrained);
            assertThat(event.detectedOn()).isEqualTo(LocalDate.of(2026, 8, 17));
        });
    }

    @Test
    void saysNothingAboutAClientWhoTrainedInsideTheWindow() {
        UUID client = UUID.randomUUID();
        when(coaching.activeRelations())
                .thenReturn(List.of(new ActiveCoaching(UUID.randomUUID(), client)));
        when(store.lastWorkoutAt(List.of(client)))
                .thenReturn(Map.of(client, NOW.minus(java.time.Duration.ofDays(6))));

        assertThat(reporter().reportInactiveClients()).isZero();
        verify(events, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }

    /** Somebody who has never trained is the most worth telling a trainer about, not the least. */
    @Test
    void reportsAClientWhoHasNeverTrained() {
        UUID client = UUID.randomUUID();
        when(coaching.activeRelations())
                .thenReturn(List.of(new ActiveCoaching(UUID.randomUUID(), client)));
        when(store.lastWorkoutAt(List.of(client))).thenReturn(Map.of());

        assertThat(reporter().reportInactiveClients()).isEqualTo(1);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(
                ClientInactive.class, event -> assertThat(event.lastWorkoutAt()).isNull());
    }

    /** Exactly seven days of silence counts: the boundary belongs to the trainer, not the client. */
    @Test
    void treatsExactlySevenDaysAsInactive() {
        UUID client = UUID.randomUUID();
        when(coaching.activeRelations())
                .thenReturn(List.of(new ActiveCoaching(UUID.randomUUID(), client)));
        when(store.lastWorkoutAt(List.of(client)))
                .thenReturn(Map.of(client, NOW.minus(InactiveClientReporter.SILENCE)));

        assertThat(reporter().reportInactiveClients()).isEqualTo(1);
    }

    /** One trainer with many clients must still cost one history query, not one per client. */
    @Test
    void asksForEveryClientsHistoryInASingleCall() {
        UUID trainer = UUID.randomUUID();
        List<ActiveCoaching> pairs = java.util.stream.Stream.generate(
                        () -> new ActiveCoaching(trainer, UUID.randomUUID()))
                .limit(30).toList();
        when(coaching.activeRelations()).thenReturn(pairs);
        when(store.lastWorkoutAt(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(Map.of());

        assertThat(reporter().reportInactiveClients()).isEqualTo(30);
        verify(store, org.mockito.Mockito.times(1))
                .lastWorkoutAt(org.mockito.ArgumentMatchers.anyCollection());
    }

    @Test
    void doesNothingWhenNobodyIsBeingCoached() {
        when(coaching.activeRelations()).thenReturn(List.of());

        assertThat(reporter().reportInactiveClients()).isZero();
        verify(store, never()).lastWorkoutAt(org.mockito.ArgumentMatchers.anyCollection());
        verify(events, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }
}
