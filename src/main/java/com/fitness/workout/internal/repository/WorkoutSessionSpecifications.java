package com.fitness.workout.internal.repository;

import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.WorkoutBlock;
import com.fitness.workout.internal.domain.WorkoutExercise;
import com.fitness.workout.internal.domain.WorkoutSession;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

/**
 * The filters of the history list, one predicate each.
 *
 * <p>Written as specifications rather than as one query with {@code :param IS NULL} guards, and not
 * as a matter of taste. A parameter bound as null carries no type, and PostgreSQL refuses the whole
 * statement — {@code could not determine data type of parameter $5} for the exercise filter. The
 * query looked correct and passed every test that supplied all of its arguments; what it could not
 * do was serve {@code GET /workouts} with no filters at all, which is how the screen opens. A
 * filter nobody asked for should not appear in the SQL, and that is what a specification gives.
 *
 * <p>Same approach and same reason as {@code AccountSpecifications} and {@code ExerciseSpecifications}.
 */
final class WorkoutSessionSpecifications {

    private WorkoutSessionSpecifications() {
    }

    static Specification<WorkoutSession> history(
            UUID userId,
            Collection<WorkoutStatus> statuses,
            @Nullable LocalDate from,
            @Nullable LocalDate to,
            @Nullable UUID exerciseId) {
        List<Specification<WorkoutSession>> asked = new ArrayList<>();
        asked.add(ofUser(userId));
        asked.add(withStatusIn(statuses));
        if (from != null) {
            asked.add(notBefore(from));
        }
        if (to != null) {
            asked.add(notAfter(to));
        }
        if (exerciseId != null) {
            asked.add(containingExercise(exerciseId));
        }
        return Specification.allOf(asked);
    }

    private static Specification<WorkoutSession> ofUser(UUID userId) {
        return (root, query, builder) -> builder.equal(root.get("userId"), userId);
    }

    /**
     * An empty set of statuses means "a status was asked for that this list never shows", and the
     * honest answer to that is an empty page rather than every session.
     */
    private static Specification<WorkoutSession> withStatusIn(Collection<WorkoutStatus> statuses) {
        return statuses.isEmpty()
                ? (root, query, builder) -> builder.disjunction()
                : (root, query, builder) -> root.get("status").in(statuses);
    }

    private static Specification<WorkoutSession> notBefore(LocalDate from) {
        return (root, query, builder) -> builder.greaterThanOrEqualTo(root.get("workoutDate"), from);
    }

    private static Specification<WorkoutSession> notAfter(LocalDate to) {
        return (root, query, builder) -> builder.lessThanOrEqualTo(root.get("workoutDate"), to);
    }

    /**
     * An {@code EXISTS} test rather than a join: a session containing an exercise three times would
     * otherwise appear three times on the page, and the count would be wrong with it.
     */
    private static Specification<WorkoutSession> containingExercise(UUID exerciseId) {
        return (root, query, builder) -> {
            Subquery<UUID> performed = query.subquery(UUID.class);
            var exercise = performed.from(WorkoutExercise.class);
            var block = exercise.<WorkoutExercise, WorkoutBlock>join("block");
            performed.select(builder.literal(exerciseId));
            performed.where(
                    builder.equal(block.get("session"), root),
                    builder.equal(exercise.get("exerciseId"), exerciseId));
            return builder.exists(performed);
        };
    }
}
