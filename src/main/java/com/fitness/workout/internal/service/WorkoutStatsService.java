package com.fitness.workout.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.api.PeriodTotals;
import com.fitness.workout.api.ProgressMetric;
import com.fitness.workout.api.ProgressPoint;
import com.fitness.workout.api.WeeklySummary;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The aggregate reads of docs/08 §8.7.
 *
 * <p>Ranges are always bounded. A missing {@code from} or {@code to} means the last twelve weeks,
 * never "everything": an unbounded series over two years of training is the query that takes the
 * site down.
 */
@Service
@RequiredArgsConstructor
public class WorkoutStatsService {

    /** docs/08 §8.7: a chart nobody asked to bound still has to be bounded. */
    private static final int DEFAULT_WEEKS = 12;
    private static final int MAX_RANGE_DAYS = 366 * 2;

    private final WorkoutStore store;
    private final WorkoutAccessRules access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<WeeklySummary> weeks(@Nullable LocalDate from, @Nullable LocalDate to) {
        CurrentUser user = access.requireVerifiedUser();
        Range range = Range.of(from, to, today());
        return store.weeklySummary(user.userId(), range.from(), range.to());
    }

    @Transactional(readOnly = true)
    public PeriodTotals summary(@Nullable LocalDate from, @Nullable LocalDate to) {
        CurrentUser user = access.requireVerifiedUser();
        Range range = Range.of(from, to, today());
        return store.periodTotals(user.userId(), range.from(), range.to());
    }

    @Transactional(readOnly = true)
    public List<ProgressPoint> progress(
            UUID exerciseId, @Nullable ProgressMetric metric,
            @Nullable LocalDate from, @Nullable LocalDate to) {
        CurrentUser user = access.requireVerifiedUser();
        Range range = Range.of(from, to, today());
        return store.progressSeries(
                user.userId(), exerciseId,
                metric == null ? ProgressMetric.WEIGHT : metric,
                range.from(), range.to());
    }

    @Transactional(readOnly = true)
    public int streakWeeks() {
        CurrentUser user = access.requireVerifiedUser();
        return store.currentStreakWeeks(user.userId(), today());
    }

    /** The weekly breakdown for one person, for the trainer view to reuse later (prompt 48). */
    @Transactional(readOnly = true)
    public List<WeeklySummary> weeksOf(UUID userId, LocalDate from, LocalDate to) {
        Range range = Range.of(from, to, today());
        return store.weeklySummary(userId, range.from(), range.to());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), clock.getZone());
    }

    private record Range(LocalDate from, LocalDate to) {

        static Range of(@Nullable LocalDate from, @Nullable LocalDate to, LocalDate today) {
            LocalDate end = to == null ? today : to;
            LocalDate start = from == null ? end.minusWeeks(DEFAULT_WEEKS) : from;
            if (start.isAfter(end)) {
                throw new BadRequestException(
                        ErrorCode.VALIDATION_FAILED, "The start of the range is after its end");
            }
            if (ChronoUnit.DAYS.between(start, end) > MAX_RANGE_DAYS) {
                throw new BadRequestException(
                        ErrorCode.VALIDATION_FAILED,
                        "A range may span at most two years");
            }
            return new Range(start, end);
        }
    }
}
