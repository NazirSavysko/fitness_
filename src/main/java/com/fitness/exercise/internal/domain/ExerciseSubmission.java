package com.fitness.exercise.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@Table(schema = "exercise_data", name = "exercise_submission")
public class ExerciseSubmission {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_id", nullable = false, updatable = false)
    private Exercise exercise;

    @Column(name = "author_user_id", nullable = false, updatable = false)
    private UUID authorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SubmissionStatus status;

    @Nullable
    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Nullable
    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Nullable
    @Column(name = "reject_reason", length = 1000)
    private String rejectReason;

    @Nullable
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_common_exercise_id")
    private Exercise createdCommonExercise;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected ExerciseSubmission() {
    }

    public ExerciseSubmission(UUID id, Exercise exercise, UUID authorUserId, Instant now) {
        this.id = Objects.requireNonNull(id, "id");
        this.exercise = Objects.requireNonNull(exercise, "exercise");
        this.authorUserId = Objects.requireNonNull(authorUserId, "authorUserId");
        exercise.requireOwnedBy(authorUserId);
        if (exercise.isHidden()) {
            throw new IllegalStateException("A hidden exercise cannot be submitted");
        }
        this.status = SubmissionStatus.PENDING;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    public void withdraw(UUID authorUserId, Instant now) {
        if (!this.authorUserId.equals(Objects.requireNonNull(authorUserId, "authorUserId"))) {
            throw new IllegalStateException("Only the author may withdraw a submission");
        }
        requirePending();
        status = SubmissionStatus.WITHDRAWN;
        touch(now);
    }

    public void accept(UUID reviewerId, Exercise commonExercise, Instant now) {
        requirePending();
        this.reviewedBy = Objects.requireNonNull(reviewerId, "reviewerId");
        this.reviewedAt = Objects.requireNonNull(now, "now");
        this.createdCommonExercise = Objects.requireNonNull(commonExercise, "commonExercise");
        commonExercise.requireCommon();
        this.rejectReason = null;
        this.status = SubmissionStatus.ACCEPTED;
        touch(now);
    }

    public void reject(UUID reviewerId, String reason, Instant now) {
        requirePending();
        String safeReason = DomainText.optional(reason, 1000, "rejectReason");
        if (safeReason == null) {
            throw new IllegalArgumentException("A rejection reason is required");
        }
        this.reviewedBy = Objects.requireNonNull(reviewerId, "reviewerId");
        this.reviewedAt = Objects.requireNonNull(now, "now");
        this.rejectReason = safeReason;
        this.createdCommonExercise = null;
        this.status = SubmissionStatus.REJECTED;
        touch(now);
    }

    public long version() {
        return version == null ? 0L : version;
    }

    private void requirePending() {
        if (status != SubmissionStatus.PENDING) {
            throw new IllegalStateException("Only a pending submission can change state");
        }
    }

    private void touch(Instant now) {
        Instant candidate = Objects.requireNonNull(now, "now");
        updatedAt = candidate.isBefore(createdAt) ? createdAt : candidate;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ExerciseSubmission submission
                && id != null && id.equals(submission.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ExerciseSubmission{id=" + id + ", status=" + status + "}";
    }
}
