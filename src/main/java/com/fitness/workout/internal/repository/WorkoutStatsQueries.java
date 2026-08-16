package com.fitness.workout.internal.repository;

import com.fitness.workout.api.PeriodTotals;
import com.fitness.workout.api.ProgressMetric;
import com.fitness.workout.api.ProgressPoint;
import com.fitness.workout.api.WeeklySummary;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * The aggregate reads, grouped by the database rather than in Java over a list of sessions.
 *
 * <p>Everything here reads the stored session-level metric columns. Nothing walks a set or a step
 * row: those are written once when a session is put away and never revisited (docs/31 item 34).
 *
 * <p>Weeks are grouped by {@code workout_date}, the date the session had in the timezone the person
 * was actually standing in when they started it. Postgres {@code date_trunc('week', …)} starts on
 * Monday, which is the ISO week the trainer's card expects.
 */
@Component
@RequiredArgsConstructor
class WorkoutStatsQueries {

    private static final String COUNTED_STATUSES = "('COMPLETED', 'ABANDONED')";

    private static final String WEEKLY_SQL = """
            SELECT (date_trunc('week', workout_date))::date AS week_start,
                   count(*)                                 AS sessions,
                   sum(total_tonnage_kg)                    AS tonnage,
                   sum(total_reps)                          AS reps,
                   sum(total_sets)                          AS sets,
                   avg(fatigue_index)                       AS fatigue
              FROM workout_data.workout_session
             WHERE user_id = :userId
               AND status IN """ + COUNTED_STATUSES + """
               AND workout_date BETWEEN :from AND :to
             GROUP BY week_start
             ORDER BY week_start
            """;

    private static final String TOTALS_SQL = """
            SELECT count(*)              AS sessions,
                   sum(total_tonnage_kg) AS tonnage,
                   sum(total_reps)       AS reps,
                   sum(total_sets)       AS sets,
                   sum(duration_sec)     AS duration,
                   avg(fatigue_index)    AS fatigue
              FROM workout_data.workout_session
             WHERE user_id = :userId
               AND status IN """ + COUNTED_STATUSES + """
               AND workout_date BETWEEN :from AND :to
            """;

    private static final String WEEKS_TRAINED_SQL = """
            SELECT DISTINCT (date_trunc('week', workout_date))::date AS week_start
              FROM workout_data.workout_session
             WHERE user_id = :userId
               AND status IN """ + COUNTED_STATUSES + """
             ORDER BY week_start DESC
            """;

    private final EntityManager entityManager;

    List<WeeklySummary> weeklySummary(UUID userId, LocalDate from, LocalDate to) {
        Query query = entityManager.createNativeQuery(WEEKLY_SQL);
        query.setParameter("userId", userId);
        query.setParameter("from", from);
        query.setParameter("to", to);

        List<WeeklySummary> weeks = new ArrayList<>();
        for (Object[] row : rows(query)) {
            LocalDate weekStart = date(row[0]);
            weeks.add(new WeeklySummary(
                    weekStart, weekStart.plusDays(6), integer(row[1]),
                    decimal(row[2]), nullableInteger(row[3]), nullableInteger(row[4]), decimal(row[5])));
        }
        return List.copyOf(weeks);
    }

    PeriodTotals periodTotals(UUID userId, LocalDate from, LocalDate to) {
        Query query = entityManager.createNativeQuery(TOTALS_SQL);
        query.setParameter("userId", userId);
        query.setParameter("from", from);
        query.setParameter("to", to);
        Object[] row = rows(query).getFirst();
        return new PeriodTotals(
                from, to, integer(row[0]), decimal(row[1]), nullableInteger(row[2]),
                nullableInteger(row[3]), nullableInteger(row[4]), decimal(row[5]));
    }

    /**
     * docs/08 §8.7: how many weeks in a row this person has trained, counting back from the week
     * they are in now. Grouping happens in the database; only the walk backwards is in Java, and it
     * stops at the first gap.
     */
    int currentStreakWeeks(UUID userId, LocalDate today) {
        Query query = entityManager.createNativeQuery(WEEKS_TRAINED_SQL);
        query.setParameter("userId", userId);

        LocalDate expected = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(
                java.time.DayOfWeek.MONDAY));
        int streak = 0;
        for (Object[] row : rows(query)) {
            LocalDate week = date(row[0]);
            if (week.isAfter(expected)) {
                continue;
            }
            // A person mid-week who has not trained yet keeps last week's streak alive.
            if (week.equals(expected) || (streak == 0 && week.equals(expected.minusWeeks(1)))) {
                streak++;
                expected = week.minusWeeks(1);
                continue;
            }
            break;
        }
        return streak;
    }

    List<ProgressPoint> progressSeries(
            UUID userId, UUID exerciseId, ProgressMetric metric, LocalDate from, LocalDate to) {
        // The expression comes from an enum, never from user input.
        String aggregate = switch (metric) {
            case WEIGHT -> "max(step.weight_kg)";
            case TONNAGE -> "sum(ws.tonnage_kg)";
            case ESTIMATED_1RM -> "max(ws.estimated_1rm)";
        };
        String sql = """
                SELECT s.workout_date AS day, %s AS value
                  FROM workout_data.workout_set ws
                  JOIN workout_data.workout_exercise we ON we.id = ws.workout_exercise_id
                  JOIN workout_data.workout_block wb ON wb.id = we.workout_block_id
                  JOIN workout_data.workout_session s ON s.id = wb.session_id
                  LEFT JOIN workout_data.workout_set_step step
                         ON step.workout_set_id = ws.id AND step.step_number = 1
                 WHERE s.user_id = :userId
                   AND we.exercise_id = :exerciseId
                   AND ws.purpose = 'WORKING'
                   AND s.status IN %s
                   AND s.workout_date BETWEEN :from AND :to
                 GROUP BY day
                HAVING %s IS NOT NULL
                 ORDER BY day
                """.formatted(aggregate, COUNTED_STATUSES, aggregate);

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("userId", userId);
        query.setParameter("exerciseId", exerciseId);
        query.setParameter("from", from);
        query.setParameter("to", to);

        List<ProgressPoint> points = new ArrayList<>();
        for (Object[] row : rows(query)) {
            BigDecimal value = decimal(row[1]);
            if (value != null) {
                points.add(new ProgressPoint(date(row[0]), value));
            }
        }
        return List.copyOf(points);
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> rows(Query query) {
        return query.getResultList();
    }

    private static LocalDate date(Object value) {
        return switch (value) {
            case LocalDate date -> date;
            case java.sql.Date date -> date.toLocalDate();
            default -> throw new IllegalStateException("Unexpected date column: " + value);
        };
    }

    private static int integer(Object value) {
        return ((Number) value).intValue();
    }

    private static @Nullable Integer nullableInteger(@Nullable Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static @Nullable BigDecimal decimal(@Nullable Object value) {
        return switch (value) {
            case null -> null;
            case BigDecimal number -> number;
            case Number number -> new BigDecimal(number.toString());
            default -> throw new IllegalStateException("Unexpected numeric column: " + value);
        };
    }
}
