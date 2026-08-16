package com.fitness.workout.internal.domain;

import com.fitness.workout.api.RecordType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * The best a person has ever done on one exercise, for one kind of measurement.
 *
 * <p>One row per user, exercise and type, enforced by a unique index and replaced when beaten. The
 * set that produced it is kept so the record can be traced back to the session it happened in.
 *
 * <p>Records are derived data: if session deletion is ever added, the records of every exercise the
 * deleted session touched have to be rebuilt from the remaining sessions in chronological order —
 * {@code MetricsBackfillService} already does exactly that and is the place to call.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "personal_record")
public class PersonalRecord {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false, updatable = false)
    private UUID exerciseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_type", nullable = false, updatable = false, length = 32)
    private RecordType recordType;

    @Column(name = "value", nullable = false, precision = 10, scale = 2)
    private BigDecimal value;

    @Nullable
    @Column(name = "workout_set_id")
    private UUID workoutSetId;

    @Column(name = "achieved_at", nullable = false)
    private Instant achievedAt;

    protected PersonalRecord() {
    }

    public PersonalRecord(
            UUID id,
            UUID userId,
            UUID exerciseId,
            RecordType recordType,
            BigDecimal value,
            @Nullable UUID workoutSetId,
            Instant achievedAt
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.exerciseId = Objects.requireNonNull(exerciseId, "exerciseId");
        this.recordType = Objects.requireNonNull(recordType, "recordType");
        this.value = Objects.requireNonNull(value, "value");
        this.workoutSetId = workoutSetId;
        this.achievedAt = Objects.requireNonNull(achievedAt, "achievedAt");
    }

    /**
     * Replaces the stored best if the candidate beats it. Equalling a record does not replace it:
     * the earlier date is the truthful one.
     *
     * @return whether the record was beaten
     */
    public boolean beatBy(BigDecimal candidate, @Nullable UUID candidateSetId, Instant achievedAt) {
        if (candidate.compareTo(value) <= 0) {
            return false;
        }
        this.value = candidate;
        this.workoutSetId = candidateSetId;
        this.achievedAt = achievedAt;
        return true;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PersonalRecord record && id != null && id.equals(record.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PersonalRecord{exerciseId=" + exerciseId + ", type=" + recordType + ", value=" + value + "}";
    }
}
