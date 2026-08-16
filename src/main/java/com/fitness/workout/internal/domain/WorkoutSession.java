package com.fitness.workout.internal.domain;

import com.fitness.workout.api.WorkoutStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A recorded training session: the aggregate root of the module and the only data the product
 * exists to keep.
 *
 * <p><strong>A session copies the plan, it never references it.</strong> Everything the plan
 * contributed — block structure, exercise names, measurement types, planned weights and
 * repetitions — is copied in at start (docs/31 items 17 and 18). From that moment the session is
 * self-contained: the trainer may rewrite the programme next week and last week's record will not
 * move. {@code planDayId} is kept for reference and is never dereferenced when reading a session.
 *
 * <p>A free session has no plan at all and works exactly the same way.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_session")
public class WorkoutSession {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Nullable
    @Column(name = "plan_id", updatable = false)
    private UUID planId;

    @Nullable
    @Column(name = "plan_day_id", updatable = false)
    private UUID planDayId;

    @Column(name = "day_name", nullable = false, length = 100)
    private String dayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private WorkoutStatus status;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Nullable
    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "user_timezone", nullable = false, length = 64)
    private String userTimezone;

    @Column(name = "workout_date", nullable = false)
    private LocalDate workoutDate;

    @Nullable
    @Column(name = "note", length = 2000)
    private String note;

    @Nullable
    @Column(name = "total_tonnage_kg", precision = 10, scale = 2)
    private BigDecimal totalTonnageKg;

    @Nullable
    @Column(name = "total_reps")
    private Integer totalReps;

    @Nullable
    @Column(name = "total_sets")
    private Integer totalSets;

    /** docs/08 §8.4: the mean exercise fatigue of the session, for comparing sessions to one another. */
    @Nullable
    @Column(name = "fatigue_index", precision = 5, scale = 2)
    private BigDecimal fatigueIndex;

    @Nullable
    @Column(name = "duration_sec")
    private Integer durationSec;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<WorkoutBlock> blocks = new ArrayList<>();

    protected WorkoutSession() {
    }

    private WorkoutSession(
            UUID id,
            UUID userId,
            @Nullable UUID planId,
            @Nullable UUID planDayId,
            String dayName,
            Instant startedAt,
            ZoneId timezone,
            Instant now
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.planId = planId;
        this.planDayId = planDayId;
        this.dayName = WorkoutNumbers.requiredText(dayName, WorkoutLimits.MAX_NAME_LENGTH, "dayName");
        this.status = WorkoutStatus.IN_PROGRESS;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.userTimezone = Objects.requireNonNull(timezone, "timezone").getId();
        // docs/07 §7.2: a session started at 23:50 belongs to that day, in the timezone the person
        // was actually standing in.
        this.workoutDate = LocalDate.ofInstant(startedAt, timezone);
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    /**
     * Starts a session against a training day. The identifier comes from the client, generated
     * offline before any server contact (docs/07 §7.8, docs/31 item 39).
     */
    public static WorkoutSession startFromPlan(
            UUID id,
            UUID userId,
            UUID planId,
            UUID planDayId,
            String dayName,
            Instant startedAt,
            ZoneId timezone,
            Instant now
    ) {
        return new WorkoutSession(
                id, userId,
                Objects.requireNonNull(planId, "planId"),
                Objects.requireNonNull(planDayId, "planDayId"),
                dayName, startedAt, timezone, now);
    }

    /** Starts a session with no programme behind it (docs/07 §7.2). */
    public static WorkoutSession startFree(
            UUID id, UUID userId, String dayName, Instant startedAt, ZoneId timezone, Instant now) {
        return new WorkoutSession(id, userId, null, null, dayName, startedAt, timezone, now);
    }

    /**
     * Replaces the whole content of the session with what the client submitted.
     *
     * <p>The submission is the complete tree, not a delta: the client holds the only live copy
     * while a session is running and has no way to reconcile a partial update after hours offline.
     */
    public void replaceContents(
            RecordedSession submitted,
            ExerciseIdentity.Resolver identities,
            Supplier<UUID> identifiers,
            Instant now
    ) {
        requireOpen();
        if (submitted.dayName() != null) {
            this.dayName = submitted.dayName();
        }
        this.note = submitted.note();
        blocks.clear();
        List<RecordedBlock> submittedBlocks = submitted.blocks();
        for (int index = 0; index < submittedBlocks.size(); index++) {
            blocks.add(WorkoutBlock.record(
                    identifiers.get(), this, index, submittedBlocks.get(index), identities, identifiers));
        }
        touch(now);
    }

    /** docs/07 §7.7. Metrics are computed here, once, and stored beside the session. */
    public void finish(Instant finishedAt, Instant now) {
        requireOpen();
        this.finishedAt = finishedAt.isBefore(startedAt) ? startedAt : finishedAt;
        this.status = WorkoutStatus.COMPLETED;
        computeMetrics();
        touch(now);
    }

    /**
     * docs/07 §7.7: closed automatically twelve hours after it started. The end time is that
     * deadline rather than the moment the job happened to run, and the sets recorded before it are
     * kept and counted.
     */
    public void abandon(Instant now) {
        requireOpen();
        this.finishedAt = startedAt.plus(WorkoutLimits.ABANDON_AFTER);
        this.status = WorkoutStatus.ABANDONED;
        computeMetrics();
        touch(now);
    }

    /**
     * docs/14 §14.4: a cancelled session is not kept and is shown nowhere. The row stays so that a
     * client still holding it offline cannot resurrect it by submitting again.
     */
    public void cancel(Instant now) {
        requireOpen();
        this.finishedAt = now.isBefore(startedAt) ? startedAt : now;
        this.status = WorkoutStatus.CANCELLED;
        blocks.clear();
        this.totalTonnageKg = null;
        this.totalReps = null;
        this.totalSets = null;
        this.fatigueIndex = null;
        this.durationSec = null;
        touch(now);
    }

    /**
     * Recomputes the stored metrics of a session that is already over, from its own steps.
     *
     * <p>Used only by the backfill. docs/31 item 34 forbids recomputing on read and forbids
     * changing a saved session retroactively when a formula changes; this exists for the one case
     * the rule does not cover — sessions recorded before the formula was implemented at all, whose
     * numbers are missing rather than different.
     */
    public void recomputeStoredMetrics() {
        if (status.open()) {
            throw new IllegalStateException("A running session has nothing to recompute yet");
        }
        computeMetrics();
    }

    public boolean abandonedBy(Instant now) {
        return status.open() && Duration.between(startedAt, now).compareTo(WorkoutLimits.ABANDON_AFTER) >= 0;
    }

    /**
     * The identities already frozen in this session, so that a resubmission keeps the names it was
     * recorded with instead of picking up a rename that happened in the meantime.
     */
    public Map<UUID, ExerciseIdentity> frozenIdentities() {
        Map<UUID, ExerciseIdentity> identities = new HashMap<>();
        for (WorkoutBlock block : blocks) {
            for (WorkoutExercise exercise : block.exercises()) {
                identities.putIfAbsent(
                        exercise.getExerciseId(),
                        new ExerciseIdentity(exercise.getExerciseName(), exercise.getMeasurementType()));
            }
        }
        return Map.copyOf(identities);
    }

    public List<WorkoutBlock> blocks() {
        return Collections.unmodifiableList(blocks);
    }

    public Optional<WorkoutSet> set(UUID setId) {
        return blocks.stream()
                .flatMap(block -> block.exercises().stream())
                .map(exercise -> exercise.set(setId))
                .flatMap(Optional::stream)
                .findFirst();
    }

    public long uploadedVideoCount() {
        return blocks.stream()
                .flatMap(block -> block.exercises().stream())
                .flatMap(exercise -> exercise.sets().stream())
                .mapToLong(WorkoutSet::uploadedVideoCount)
                .sum();
    }

    public boolean ownedBy(UUID candidate) {
        return userId.equals(candidate);
    }

    public void requireOpen() {
        if (!status.open()) {
            throw new IllegalStateException("A session that is over cannot be changed");
        }
    }

    public long version() {
        return version == null ? 0L : version;
    }

    /**
     * docs/08 §8.1–8.3. Warm-ups enter no metric; a measurement type with no tonnage leaves the
     * column null rather than zero; and the session set counter sums sets across exercises, never
     * across blocks (docs/31 item 29).
     */
    private void computeMetrics() {
        blocks.forEach(WorkoutBlock::computeMetrics);
        BigDecimal tonnage = null;
        Integer repetitions = null;
        int sets = 0;
        List<@Nullable BigDecimal> exerciseFatigue = new ArrayList<>();
        for (WorkoutBlock block : blocks) {
            for (WorkoutExercise exercise : block.exercises()) {
                exerciseFatigue.add(exercise.getFatigueLastPct());
                if (exercise.getTonnageKg() != null) {
                    tonnage = tonnage == null
                            ? exercise.getTonnageKg()
                            : tonnage.add(exercise.getTonnageKg());
                }
                if (exercise.getReps() != null) {
                    repetitions = repetitions == null
                            ? exercise.getReps()
                            : repetitions + exercise.getReps();
                }
                if (exercise.getWorkingSets() != null) {
                    sets += exercise.getWorkingSets();
                }
            }
        }
        this.totalTonnageKg = tonnage;
        this.totalReps = repetitions;
        this.totalSets = sets;
        // docs/08 §8.4: the mean of the exercise fatigues, over the exercises where one exists.
        this.fatigueIndex = com.fitness.workout.internal.metrics.MetricCalculator
                .sessionFatigueIndex(exerciseFatigue);
        this.durationSec = finishedAt == null
                ? null
                : (int) Math.min(Duration.between(startedAt, finishedAt).toSeconds(), Integer.MAX_VALUE);
    }

    private void touch(Instant now) {
        updatedAt = now.isBefore(createdAt) ? createdAt : now;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof WorkoutSession session && id != null && id.equals(session.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutSession{id=" + id + ", status=" + status + ", startedAt=" + startedAt + "}";
    }
}
