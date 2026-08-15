package com.fitness.workout.internal.domain;

import com.fitness.plan.api.BlockType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * One block of a recorded session.
 *
 * <p>The block level is preserved into the record because the two set counts of docs/08 §8.3 are
 * different numbers: a superset over three rounds is three block sets and three sets for each of
 * its exercises. They are stored separately and are never added together.
 */
@Getter
@Entity
@Table(schema = "workout_data", name = "workout_block")
public class WorkoutBlock {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private WorkoutSession session;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private BlockType type;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "planned_rounds", nullable = false)
    private int plannedRounds;

    @Column(name = "completed_rounds", nullable = false)
    private int completedRounds;

    @Column(name = "rest_after_round_sec", nullable = false)
    private int restAfterRoundSec;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "block", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<WorkoutExercise> exercises = new ArrayList<>();

    protected WorkoutBlock() {
    }

    private WorkoutBlock(UUID id, WorkoutSession session, int orderIndex, RecordedBlock recorded) {
        this.id = Objects.requireNonNull(id, "id");
        this.session = Objects.requireNonNull(session, "session");
        this.type = recorded.type();
        this.orderIndex = WorkoutNumbers.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
        this.plannedRounds = recorded.plannedRounds();
        this.restAfterRoundSec = recorded.restAfterRoundSec();
        this.completedRounds = recorded.completedRounds();
    }

    static WorkoutBlock record(
            UUID id,
            WorkoutSession session,
            int orderIndex,
            RecordedBlock recorded,
            ExerciseIdentity.Resolver identities,
            Supplier<UUID> identifiers
    ) {
        WorkoutBlock block = new WorkoutBlock(id, session, orderIndex, recorded);
        List<RecordedExercise> recordedExercises = recorded.exercises();
        for (int index = 0; index < recordedExercises.size(); index++) {
            RecordedExercise exercise = recordedExercises.get(index);
            block.exercises.add(WorkoutExercise.record(
                    identifiers.get(), block, index, exercise,
                    identities.resolve(exercise.exerciseId()), identifiers));
        }
        return block;
    }

    void computeMetrics() {
        exercises.forEach(WorkoutExercise::computeMetrics);
    }

    public List<WorkoutExercise> exercises() {
        return Collections.unmodifiableList(exercises);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof WorkoutBlock block && id != null && id.equals(block.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkoutBlock{id=" + id + ", type=" + type + ", orderIndex=" + orderIndex + "}";
    }
}
