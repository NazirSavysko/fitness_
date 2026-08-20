package com.fitness.exercise.internal.service;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JpaExerciseFacade implements ExerciseFacade {

    private static final int MAXIMUM_BATCH_SIZE = 500;

    private final ExerciseStore store;
    private final ExerciseSubmissionStore submissions;

    @Override
    @Transactional(readOnly = true)
    public Optional<ExerciseSummary> findById(UUID exerciseId) {
        return store.findByIdForReference(exerciseId)
                .map(exercise -> ExerciseMapper.toSummary(exercise, "en"));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, ExerciseSummary> findAllById(Collection<UUID> exerciseIds) {
        Objects.requireNonNull(exerciseIds, "exerciseIds");
        if (exerciseIds.size() > MAXIMUM_BATCH_SIZE) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED,
                    "An exercise summary batch may contain at most 500 ids");
        }
        if (exerciseIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Exercise> found = new HashMap<>();
        store.findAllByIdsForReference(exerciseIds)
                .forEach(exercise -> found.put(exercise.getId(), exercise));
        Map<UUID, ExerciseSummary> ordered = new LinkedHashMap<>();
        for (UUID exerciseId : exerciseIds) {
            Exercise exercise = found.get(exerciseId);
            if (exercise != null) {
                ordered.put(exerciseId, ExerciseMapper.toSummary(exercise, "en"));
            }
        }
        return Collections.unmodifiableMap(ordered);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUsableBy(UUID exerciseId, UUID userId) {
        return store.findUsableById(exerciseId, userId).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public long countCommonExercises() {
        return store.countCommon();
    }

    @Override
    @Transactional(readOnly = true)
    public long countPendingSubmissions() {
        return submissions.countPending();
    }
}
