package com.fitness.workout.internal.repository;

import com.fitness.workout.api.LastPerformance;
import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.WorkoutSession;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/**
 * The only way into the tables of this module.
 *
 * <p>{@link #loadTree(UUID)} materialises a whole session in five queries — one per level — so
 * reading a session with two hundred steps costs the same as reading one with two.
 */
@Repository
@RequiredArgsConstructor
public class WorkoutStore {

    private static final Sort RECENT_FIRST =
            Sort.by(Sort.Direction.DESC, "startedAt").and(Sort.by(Sort.Direction.DESC, "id"));
    /** docs/14 §14.4: a cancelled session is shown nowhere. */
    private static final Set<WorkoutStatus> VISIBLE = Set.of(
            WorkoutStatus.IN_PROGRESS, WorkoutStatus.COMPLETED, WorkoutStatus.ABANDONED);

    private final WorkoutSessionRepository sessions;
    private final WorkoutBlockRepository blocks;
    private final WorkoutExerciseRepository exercises;
    private final WorkoutSetRepository sets;
    private final LastPerformanceQuery lastPerformance;

    public Optional<WorkoutSession> findById(UUID sessionId) {
        return sessions.findById(sessionId);
    }

    /** Locks the row for the duration of an ingestion so concurrent submissions queue rather than race. */
    public Optional<WorkoutSession> findForUpdate(UUID sessionId) {
        return sessions.findByIdForUpdate(sessionId);
    }

    /** A fully materialised session: five levels, five queries, nothing lazy left behind. */
    public Optional<WorkoutSession> loadTree(UUID sessionId) {
        Optional<WorkoutSession> root = sessions.findTreeRoot(sessionId);
        if (root.isEmpty()) {
            return root;
        }
        blocks.findBlocksWithExercises(sessionId);
        exercises.findExercisesWithSets(sessionId);
        sets.findSetsWithSteps(sessionId);
        sets.findSetsWithVideos(sessionId);
        return root;
    }

    public Optional<WorkoutSession> findInProgress(UUID userId) {
        return sessions.findByUserIdAndStatus(userId, WorkoutStatus.IN_PROGRESS);
    }

    public Optional<UUID> findInProgressId(UUID userId) {
        return sessions.findIdsByUserAndStatus(userId, WorkoutStatus.IN_PROGRESS).stream().findFirst();
    }

    public Page<WorkoutSession> listHistory(UUID userId, Pageable pageable) {
        return sessions.findByUserIdAndStatusIn(userId, VISIBLE, page(pageable));
    }

    /** Sessions that have been running longer than the abandonment window, oldest first. */
    public List<UUID> findStaleSessionIds(Instant cutoff, int limit) {
        return sessions.findStaleSessionIds(
                WorkoutStatus.IN_PROGRESS, cutoff, PageRequest.of(0, Math.max(1, limit)));
    }

    public boolean isExerciseRecordedAnywhere(UUID exerciseId) {
        return exercises.existsForExercise(exerciseId);
    }

    public boolean hasAnyWorkoutForPlan(UUID planId) {
        return sessions.countForPlan(planId) > 0;
    }

    public boolean isPlanDayInProgress(UUID planDayId) {
        return sessions.countForPlanDayWithStatus(planDayId, WorkoutStatus.IN_PROGRESS) > 0;
    }

    public long countVideosSince(UUID userId, Instant since) {
        return sets.countVideosSince(userId, since);
    }

    public Map<UUID, LastPerformance> lastPerformance(UUID userId, Collection<UUID> exerciseIds) {
        return lastPerformance.execute(userId, exerciseIds);
    }

    public WorkoutSession save(WorkoutSession session) {
        return sessions.save(session);
    }

    public WorkoutSession saveAndFlush(WorkoutSession session) {
        return sessions.saveAndFlush(session);
    }

    public void flush() {
        sessions.flush();
    }

    private static Pageable page(Pageable pageable) {
        int size = Math.max(1, Math.min(pageable.getPageSize(), 100));
        return PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, RECENT_FIRST);
    }
}
