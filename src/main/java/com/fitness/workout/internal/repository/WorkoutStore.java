package com.fitness.workout.internal.repository;

import com.fitness.workout.api.LastPerformance;
import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.WorkoutSession;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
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
    /** Sessions that are over and count towards history and metrics. */
    private static final Set<WorkoutStatus> RECORDED = Set.of(
            WorkoutStatus.COMPLETED, WorkoutStatus.ABANDONED);

    private final WorkoutSessionRepository sessions;
    private final WorkoutBlockRepository blocks;
    private final WorkoutExerciseRepository exercises;
    private final WorkoutSetRepository sets;
    private final PersonalRecordRepository records;
    private final LastPerformanceQuery lastPerformance;
    private final WorkoutStatsQueries stats;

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

    public Page<WorkoutSession> listHistory(
            UUID userId,
            @Nullable LocalDate from,
            @Nullable LocalDate to,
            @Nullable UUID exerciseId,
            @Nullable WorkoutStatus status,
            Pageable pageable) {
        Set<WorkoutStatus> statuses = status == null
                ? VISIBLE
                : (VISIBLE.contains(status) ? Set.of(status) : Set.of());
        return sessions.findAll(
                WorkoutSessionSpecifications.history(userId, statuses, from, to, exerciseId),
                page(pageable));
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

    /**
     * Sessions and tonnage since a moment, per person, in one query (docs/09 §9.4 step 1).
     *
     * <p>Returned as a map so the caller cannot accidentally iterate it into more queries.
     */
    public Map<UUID, ClientActivity> activitySince(Collection<UUID> userIds, Instant since) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, ClientActivity> activity = new LinkedHashMap<>();
        for (WorkoutSessionRepository.ClientActivityRow row
                : sessions.activitySince(userIds, RECORDED, since)) {
            activity.put(
                    row.getUserId(),
                    new ClientActivity(
                            row.getSessions(),
                            row.getTonnageKg() == null
                                    ? java.math.BigDecimal.ZERO : row.getTonnageKg(),
                            row.getLastWorkoutAt()));
        }
        return activity;
    }

    /**
     * Sessions in a window, how much was lifted in them, and when this person last trained at all.
     *
     * @param lastWorkoutAt reaches outside the window on purpose — a client who has not trained for
     *                      a month has zero sessions and a date, and the date is the useful half
     */
    public record ClientActivity(
            int sessions, java.math.BigDecimal tonnageKg, @Nullable Instant lastWorkoutAt) {
    }

    /** How many recorded sessions this person has (docs/13 §13.1: a count, never a list). */
    public long countRecordedOf(UUID userId) {
        return sessions.countOfUser(userId, RECORDED);
    }

    /** How many recorded sessions the installation holds, since a moment or since ever. */
    public long countRecorded(@Nullable Instant since) {
        return since == null ? sessions.countAll(RECORDED) : sessions.countAllSince(RECORDED, since);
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

    public List<com.fitness.workout.api.WeeklySummary> weeklySummary(
            UUID userId, java.time.LocalDate from, java.time.LocalDate to) {
        return stats.weeklySummary(userId, from, to);
    }

    public com.fitness.workout.api.PeriodTotals periodTotals(
            UUID userId, java.time.LocalDate from, java.time.LocalDate to) {
        return stats.periodTotals(userId, from, to);
    }

    public int currentStreakWeeks(UUID userId, java.time.LocalDate today) {
        return stats.currentStreakWeeks(userId, today);
    }

    public List<com.fitness.workout.api.ProgressPoint> progressSeries(
            UUID userId,
            UUID exerciseId,
            com.fitness.workout.api.ProgressMetric metric,
            java.time.LocalDate from,
            java.time.LocalDate to) {
        return stats.progressSeries(userId, exerciseId, metric, from, to);
    }

    /** docs/23 §23.10: a direct hit on the unique key, never a scan. */
    public Optional<com.fitness.workout.internal.domain.PersonalRecord> findPersonalRecord(
            UUID userId, UUID exerciseId, com.fitness.workout.api.RecordType recordType) {
        return records.findByUserIdAndExerciseIdAndRecordType(userId, exerciseId, recordType);
    }

    public com.fitness.workout.internal.domain.PersonalRecord savePersonalRecord(
            com.fitness.workout.internal.domain.PersonalRecord record) {
        return records.save(record);
    }

    public Page<com.fitness.workout.internal.domain.PersonalRecord> listPersonalRecords(
            UUID userId, Pageable pageable) {
        return records.findByUserIdOrderByAchievedAtDescIdDesc(userId, pageable);
    }

    public List<com.fitness.workout.internal.domain.PersonalRecord> listPersonalRecords(
            UUID userId, UUID exerciseId) {
        return records.findByUserIdAndExerciseId(userId, exerciseId);
    }

    /** Used by the backfill, which rebuilds a person's records from scratch, and by account deletion. */
    public void deletePersonalRecords(UUID userId) {
        records.deleteByUserId(userId);
    }

    /**
     * Everything this person trained, removed on account deletion (docs/21 §21.1).
     *
     * <p>Records go first. {@code personal_record} points at the set that produced it with {@code ON
     * DELETE SET NULL}, so removing sessions first would leave the records behind with a dangling
     * origin rather than removing them.
     */
    public int deleteAllOfUser(UUID userId) {
        records.deleteByUserId(userId);
        return sessions.deleteAllOfUser(userId);
    }

    /** When each of these people last trained. One query, whatever the size of the list. */
    public Map<UUID, Instant> lastWorkoutAt(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Instant> latest = new java.util.HashMap<>();
        for (Object[] row : sessions.findLastWorkoutAt(userIds, RECORDED)) {
            latest.put((UUID) row[0], (Instant) row[1]);
        }
        return Map.copyOf(latest);
    }

    /** Recorded sessions, oldest first, so the backfill replays history in the order it happened. */
    public List<UUID> findRecordedSessionIds(int page, int size) {
        return sessions.findRecordedSessionIds(
                RECORDED, PageRequest.of(Math.max(page, 0), Math.max(1, size)));
    }

    public List<UUID> findRecordedSessionIdsOfUserOldestFirst(UUID userId) {
        return sessions.findRecordedSessionIdsOfUser(userId, RECORDED);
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

    /** Asked by {@code chat} through its port, so a comment can find whose video it is about. */
    public Optional<UUID> findVideoOwner(UUID videoId) {
        return sets.findVideoOwner(videoId).stream().findFirst();
    }

    /** Session-to-owner for a whole list, in one statement. Unknown sessions are simply absent. */
    public Map<UUID, UUID> findSessionOwners(Collection<UUID> sessionIds) {
        if (sessionIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> owners = new LinkedHashMap<>(sessionIds.size());
        for (Object[] row : sessions.findOwners(sessionIds, VISIBLE)) {
            owners.put((UUID) row[0], (UUID) row[1]);
        }
        return Map.copyOf(owners);
    }

    private static Pageable page(Pageable pageable) {
        int size = Math.max(1, Math.min(pageable.getPageSize(), 100));
        return PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, RECENT_FIRST);
    }
}
