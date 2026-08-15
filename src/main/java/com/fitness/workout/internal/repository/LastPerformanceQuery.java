package com.fitness.workout.internal.repository;

import com.fitness.workout.api.LastPerformance;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * "What did I do last time?" — docs/07 §7.1 calls this the reason people keep a training diary at
 * all, and it is asked for every exercise on the screen at once.
 *
 * <p>One query, whatever the number of exercises. A window function picks the most recent session
 * per exercise and the working sets of that session come back with it, so the screen is filled from
 * a single round trip rather than one per row.
 */
@Component
@RequiredArgsConstructor
class LastPerformanceQuery {

    private static final String SQL = """
            SELECT exercise_id, session_id, started_at, set_number, weight_kg, reps, duration_sec, distance_m
              FROM (
                    SELECT we.exercise_id,
                           s.id           AS session_id,
                           s.started_at,
                           ws.set_number,
                           st.weight_kg,
                           st.reps,
                           st.duration_sec,
                           st.distance_m,
                           DENSE_RANK() OVER (
                               PARTITION BY we.exercise_id
                               ORDER BY s.started_at DESC, s.id DESC
                           ) AS session_rank
                      FROM workout_data.workout_exercise we
                      JOIN workout_data.workout_block wb ON wb.id = we.workout_block_id
                      JOIN workout_data.workout_session s ON s.id = wb.session_id
                      JOIN workout_data.workout_set ws ON ws.workout_exercise_id = we.id
                      JOIN workout_data.workout_set_step st ON st.workout_set_id = ws.id
                     WHERE s.user_id = :userId
                       AND s.status IN ('COMPLETED', 'ABANDONED')
                       AND we.exercise_id IN (:exerciseIds)
                       AND ws.purpose = 'WORKING'
                       AND st.step_number = 1
                   ) ranked
             WHERE session_rank = 1
             ORDER BY exercise_id, set_number
            """;

    private final EntityManager entityManager;

    Map<UUID, LastPerformance> execute(UUID userId, Collection<UUID> exerciseIds) {
        if (exerciseIds.isEmpty()) {
            return Map.of();
        }
        Query query = entityManager.createNativeQuery(SQL);
        query.setParameter("userId", userId);
        query.setParameter("exerciseIds", exerciseIds);

        Map<UUID, UUID> sessionByExercise = new LinkedHashMap<>();
        Map<UUID, Instant> performedAt = new LinkedHashMap<>();
        Map<UUID, List<LastPerformance.PerformedSet>> setsByExercise = new LinkedHashMap<>();

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        for (Object[] row : rows) {
            UUID exerciseId = uuid(row[0]);
            sessionByExercise.putIfAbsent(exerciseId, uuid(row[1]));
            performedAt.putIfAbsent(exerciseId, instant(row[2]));
            setsByExercise
                    .computeIfAbsent(exerciseId, key -> new ArrayList<>())
                    .add(new LastPerformance.PerformedSet(
                            integer(row[3]), decimal(row[4]), integer(row[5]),
                            nullableInteger(row[6]), decimal(row[7])));
        }

        Map<UUID, LastPerformance> performances = new LinkedHashMap<>(sessionByExercise.size());
        sessionByExercise.forEach((exerciseId, sessionId) -> performances.put(
                exerciseId,
                new LastPerformance(
                        exerciseId, sessionId, performedAt.get(exerciseId), setsByExercise.get(exerciseId))));
        return Map.copyOf(performances);
    }

    private static UUID uuid(Object value) {
        return switch (value) {
            case UUID id -> id;
            case String text -> UUID.fromString(text);
            default -> throw new IllegalStateException("Unexpected identifier column: " + value);
        };
    }

    private static Instant instant(Object value) {
        return switch (value) {
            case Instant moment -> moment;
            case OffsetDateTime moment -> moment.toInstant();
            case java.sql.Timestamp moment -> moment.toInstant();
            default -> throw new IllegalStateException("Unexpected timestamp column: " + value);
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
            case Number number -> BigDecimal.valueOf(number.doubleValue());
            default -> throw new IllegalStateException("Unexpected numeric column: " + value);
        };
    }
}
