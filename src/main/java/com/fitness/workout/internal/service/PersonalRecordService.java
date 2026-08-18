package com.fitness.workout.internal.service;

import com.fitness.workout.api.PersonalRecordSummary;
import com.fitness.workout.api.RecordType;
import com.fitness.workout.internal.domain.PersonalRecord;
import com.fitness.workout.internal.domain.WorkoutBlock;
import com.fitness.workout.internal.domain.WorkoutExercise;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.domain.WorkoutSet;
import com.fitness.workout.internal.domain.WorkoutSetStep;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * docs/08 §8.5. Records are found automatically when a session is put away; there is no endpoint
 * that lets somebody type one in.
 *
 * <p>Working sets only, and a multi-step set contributes its first step — the same rule as
 * estimated strength, for the same reason: the dropped weights that follow are performed past
 * failure and are not what the person is capable of.
 */
@Service
@RequiredArgsConstructor
public class PersonalRecordService {

    private final WorkoutStore store;

    /**
     * Updates the stored bests from a session that has just been put away.
     *
     * @return the records this session set, so the client can celebrate them straight away
     */
    @Transactional
    public List<PersonalRecordSummary> applyFrom(WorkoutSession session) {
        Instant achievedAt = session.getFinishedAt() == null
                ? session.getStartedAt()
                : session.getFinishedAt();
        Map<UUID, Map<RecordType, Candidate>> candidates = candidatesOf(session);

        List<PersonalRecordSummary> beaten = new ArrayList<>();
        candidates.forEach((exerciseId, byType) -> byType.forEach((type, candidate) -> {
            Optional<PersonalRecord> stored =
                    store.findPersonalRecord(session.getUserId(), exerciseId, type);
            if (stored.isPresent()) {
                if (stored.get().beatBy(candidate.value(), candidate.setId(), achievedAt)) {
                    beaten.add(toSummary(stored.get(), candidate.exerciseName(), true));
                }
                return;
            }
            PersonalRecord created = store.savePersonalRecord(new PersonalRecord(
                    UUID.randomUUID(), session.getUserId(), exerciseId, type,
                    candidate.value(), candidate.setId(), achievedAt));
            beaten.add(toSummary(created, candidate.exerciseName(), true));
        }));
        return List.copyOf(beaten);
    }

    @Transactional(readOnly = true)
    /**
     * docs/31 item 46: every list is served a page at a time. Records grow with the number of
     * exercises a person has ever performed, five rows apiece, so this is the one records endpoint
     * with no natural ceiling.
     */
    public Page<PersonalRecordSummary> listAll(UUID userId, Pageable pageable) {
        return store.listPersonalRecords(userId, pageable)
                .map(record -> toSummary(record, null, false));
    }

    @Transactional(readOnly = true)
    public List<PersonalRecordSummary> listFor(UUID userId, UUID exerciseId) {
        return store.listPersonalRecords(userId, exerciseId).stream()
                .map(record -> toSummary(record, null, false))
                .toList();
    }

    /** The best of each kind this session produced, per exercise. */
    private static Map<UUID, Map<RecordType, Candidate>> candidatesOf(WorkoutSession session) {
        Map<UUID, Map<RecordType, Candidate>> candidates = new LinkedHashMap<>();
        Map<UUID, BigDecimal> sessionTonnage = new LinkedHashMap<>();
        Map<UUID, String> names = new LinkedHashMap<>();

        for (WorkoutBlock block : session.blocks()) {
            for (WorkoutExercise exercise : block.exercises()) {
                UUID exerciseId = exercise.getExerciseId();
                names.putIfAbsent(exerciseId, exercise.getExerciseName());
                for (WorkoutSet set : exercise.sets()) {
                    if (!set.working() || !set.performed()) {
                        continue;
                    }
                    Map<RecordType, Candidate> byType =
                            candidates.computeIfAbsent(exerciseId, key -> new EnumMap<>(RecordType.class));
                    WorkoutSetStep opening = set.steps().getFirst();
                    offer(byType, RecordType.MAX_WEIGHT, opening.getWeightKg(), set.getId(),
                            names.get(exerciseId));
                    offer(byType, RecordType.MAX_REPS, decimal(set.getTotalReps()), set.getId(),
                            names.get(exerciseId));
                    offer(byType, RecordType.MAX_SET_TONNAGE, set.getTonnageKg(), set.getId(),
                            names.get(exerciseId));
                    offer(byType, RecordType.MAX_ESTIMATED_1RM, set.getEstimatedOneRepMax(),
                            set.getId(), names.get(exerciseId));
                }
                // docs/08 §8.5: the most work done on one exercise within one session. An exercise
                // appearing in two blocks of the same session counts as one total.
                if (exercise.getTonnageKg() != null) {
                    sessionTonnage.merge(exerciseId, exercise.getTonnageKg(), BigDecimal::add);
                }
            }
        }
        sessionTonnage.forEach((exerciseId, tonnage) -> offer(
                candidates.computeIfAbsent(exerciseId, key -> new EnumMap<>(RecordType.class)),
                RecordType.MAX_EXERCISE_TONNAGE, tonnage, null, names.get(exerciseId)));
        return candidates;
    }

    private static void offer(
            Map<RecordType, Candidate> byType,
            RecordType type,
            @Nullable BigDecimal value,
            @Nullable UUID setId,
            @Nullable String exerciseName) {
        if (value == null) {
            return;
        }
        Candidate current = byType.get(type);
        if (current == null || value.compareTo(current.value()) > 0) {
            byType.put(type, new Candidate(value, setId, exerciseName));
        }
    }

    private static PersonalRecordSummary toSummary(
            PersonalRecord record, @Nullable String exerciseName, boolean justSet) {
        return new PersonalRecordSummary(
                record.getExerciseId(), exerciseName, record.getRecordType(), record.getValue(),
                record.getWorkoutSetId(), record.getAchievedAt(), justSet);
    }

    private static @Nullable BigDecimal decimal(@Nullable Integer value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private record Candidate(BigDecimal value, @Nullable UUID setId, @Nullable String exerciseName) {
    }
}
