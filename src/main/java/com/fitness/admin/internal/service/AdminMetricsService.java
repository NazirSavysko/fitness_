package com.fitness.admin.internal.service;

import com.fitness.auth.api.AccountStatistics;
import com.fitness.auth.api.AuthFacade;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.StorageTotals;
import com.fitness.workout.api.WorkoutFacade;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * The metrics page, computed from six facades and then left alone for a while.
 *
 * <p><strong>Cached deliberately.</strong> Every number here is an aggregate over a full table, and
 * an uncached metrics page is a self-inflicted outage: one administrator leaving the tab open on a
 * thirty-second refresh would run a dozen full scans a minute against the same tables the
 * application serves requests from. Nobody needs a live count of anything on this page, so it is
 * taken once every few minutes and stamped with when it was taken.
 *
 * <p>In memory and per instance, like the access cache of {@code coaching}: a distributed cache for
 * a page one person looks at would be infrastructure bought to solve a problem nobody has.
 */
@Service
@RequiredArgsConstructor
public class AdminMetricsService {

    /** Long enough that a refresh costs nothing, short enough that the numbers are still today's. */
    static final Duration TIME_TO_LIVE = Duration.ofMinutes(5);

    private static final Duration WEEK = Duration.ofDays(7);
    private static final Duration MONTH = Duration.ofDays(30);

    private final AuthFacade accounts;
    private final WorkoutFacade workouts;
    private final CoachingFacade coaching;
    private final MediaFacade media;
    private final ExerciseFacade exercises;
    private final Clock clock;

    private final AtomicReference<@Nullable AdminMetrics> cached = new AtomicReference<>();

    public AdminMetrics current() {
        Instant now = clock.instant();
        AdminMetrics previous = cached.get();
        if (previous != null && previous.computedAt().isAfter(now.minus(TIME_TO_LIVE))) {
            return previous;
        }
        AdminMetrics fresh = compute(now);
        cached.set(fresh);
        return fresh;
    }

    private AdminMetrics compute(Instant now) {
        AccountStatistics statistics = accounts.statistics(now.minus(WEEK), now.minus(MONTH));
        StorageTotals storage = media.storageTotals();
        return new AdminMetrics(
                statistics.total(),
                statistics.byRole(),
                statistics.byStatus(),
                statistics.activeLast7Days(),
                statistics.activeLast30Days(),
                workouts.countWorkouts(null),
                workouts.countWorkouts(now.minus(WEEK)),
                coaching.countActiveRelations(),
                storage.fileCount(),
                storage.totalBytes(),
                exercises.countCommonExercises(),
                exercises.countPendingSubmissions(),
                now);
    }
}
