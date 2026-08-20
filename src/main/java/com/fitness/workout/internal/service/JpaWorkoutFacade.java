package com.fitness.workout.internal.service;

import com.fitness.workout.api.LastPerformance;
import com.fitness.workout.api.WorkoutFacade;
import com.fitness.workout.api.WorkoutSummary;
import com.fitness.workout.internal.mapper.WorkoutMapper;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The published side of the module. */
@Service
@RequiredArgsConstructor
public class JpaWorkoutFacade implements WorkoutFacade {

    private static final int MAXIMUM_BATCH_SIZE = 200;

    private final WorkoutStore store;
    private final WorkoutAccessRules access;

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkoutSummary> findById(UUID workoutId, UUID requesterId) {
        return store.findById(workoutId)
                .filter(session -> access.canRead(session, requesterId))
                .filter(session -> session.getStatus().visible() || session.ownedBy(requesterId))
                .map(WorkoutMapper::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findInProgressSessionId(UUID userId) {
        return store.findInProgressId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, LastPerformance> lastPerformance(UUID userId, Collection<UUID> exerciseIds) {
        if (exerciseIds.isEmpty()) {
            return Map.of();
        }
        if (exerciseIds.size() > MAXIMUM_BATCH_SIZE) {
            throw new com.fitness.shared.error.BadRequestException(
                    com.fitness.shared.error.ErrorCode.VALIDATION_FAILED,
                    "At most " + MAXIMUM_BATCH_SIZE + " exercises may be asked about at once");
        }
        return store.lastPerformance(userId, exerciseIds);
    }

    @Override
    @Transactional(readOnly = true)
    public long countWorkoutsOf(UUID userId) {
        return store.countRecordedOf(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countWorkouts(@Nullable Instant since) {
        return store.countRecorded(since);
    }
}
