package com.fitness.admin.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.AccountStatistics;
import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.AuthFacade;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.StorageTotals;
import com.fitness.workout.api.WorkoutFacade;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/13 §13.1: aggregates, from the modules that own the rows, and cached. */
class AdminMetricsServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");

    private final AuthFacade accounts = mock(AuthFacade.class);
    private final WorkoutFacade workouts = mock(WorkoutFacade.class);
    private final CoachingFacade coaching = mock(CoachingFacade.class);
    private final MediaFacade media = mock(MediaFacade.class);
    private final ExerciseFacade exercises = mock(ExerciseFacade.class);

    private Instant now = NOW;
    private final Clock movingClock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private final AdminMetricsService service =
            new AdminMetricsService(accounts, workouts, coaching, media, exercises, movingClock);

    @BeforeEach
    void numbers() {
        when(accounts.statistics(any(), any())).thenReturn(new AccountStatistics(
                12L,
                Map.of(ApplicationRole.USER, 12L, ApplicationRole.TRAINER, 3L),
                Map.of(AccountState.ACTIVE, 11L, AccountState.BLOCKED, 1L),
                5L,
                9L));
        when(workouts.countWorkouts(null)).thenReturn(400L);
        when(workouts.countWorkouts(any())).thenReturn(400L);
        when(coaching.countActiveRelations()).thenReturn(3L);
        when(media.storageTotals()).thenReturn(new StorageTotals(120L, 4096L));
        when(exercises.countCommonExercises()).thenReturn(41L);
        when(exercises.countPendingSubmissions()).thenReturn(2L);
    }

    @Test
    void everyNumberComesFromTheModuleThatOwnsIt() {
        AdminMetrics metrics = service.current();

        assertThat(metrics.accountsTotal()).isEqualTo(12L);
        assertThat(metrics.accountsActiveLast7Days()).isEqualTo(5L);
        assertThat(metrics.activeCoachingRelations()).isEqualTo(3L);
        assertThat(metrics.storedFileCount()).isEqualTo(120L);
        assertThat(metrics.catalogueExercises()).isEqualTo(41L);
        assertThat(metrics.pendingSubmissions()).isEqualTo(2L);
        assertThat(metrics.computedAt()).isEqualTo(NOW);
    }

    /**
     * docs/53 §10 test 22. An uncached metrics page is a full scan of every table per refresh, and
     * one administrator with the tab open is enough to notice.
     */
    @Test
    @DisplayName("A second request inside the window runs no query at all")
    void theNumbersAreCached() {
        service.current();
        now = NOW.plusSeconds(60);
        service.current();

        verify(accounts, times(1)).statistics(any(), any());
        verify(media, times(1)).storageTotals();
    }

    @Test
    void theyAreRecomputedOnceTheWindowHasPassed() {
        service.current();
        now = NOW.plus(AdminMetricsService.TIME_TO_LIVE).plusSeconds(1);
        AdminMetrics second = service.current();

        verify(accounts, times(2)).statistics(any(), any());
        assertThat(second.computedAt()).isEqualTo(now);
    }
}
