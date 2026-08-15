package com.fitness.plan.internal.domain;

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
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A group of exercises performed together. The level exists always: a plain exercise is a block of
 * type {@code SINGLE} holding one exercise (docs/06 §6.2, docs/31 item 26).
 *
 * <p>The automatic type transitions of docs/06 §6.3 happen here rather than in a service or in a
 * client, so a block can never be left describing itself wrongly.
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "plan_block")
public class PlanBlock implements OrderedChild {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_day_id", nullable = false)
    private PlanDay day;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private BlockType type;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "rounds", nullable = false)
    private int rounds;

    @Column(name = "rest_after_round_sec", nullable = false)
    private int restAfterRoundSec;

    @Column(name = "rest_inside_round_sec", nullable = false)
    private int restInsideRoundSec;

    @Nullable
    @Column(name = "note", length = 1000)
    private String note;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "block", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<PlanBlockExercise> exercises = new ArrayList<>();

    protected PlanBlock() {
    }

    PlanBlock(UUID id, PlanDay day, int orderIndex, int rounds, int restAfterRoundSec) {
        this.id = Objects.requireNonNull(id, "id");
        this.day = Objects.requireNonNull(day, "day");
        this.orderIndex = Ranges.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
        this.type = BlockType.SINGLE;
        this.rounds = Ranges.required(rounds, PlanLimits.MIN_ROUNDS, PlanLimits.MAX_ROUNDS, "rounds");
        this.restAfterRoundSec = Ranges.required(
                restAfterRoundSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restAfterRoundSec");
        this.restInsideRoundSec = 0;
    }

    public PlanBlockExercise addExercise(UUID planExerciseId, UUID exerciseId, ExerciseTargets targets) {
        if (containsExercise(exerciseId)) {
            throw new IllegalArgumentException("The same exercise cannot appear twice inside one block");
        }
        BlockType prospective = BlockTypes.forExerciseCount(type, exercises.size() + 1);
        if (exercises.size() + 1 > BlockTypes.maximumExercises(prospective)) {
            throw new IllegalArgumentException(
                    "A " + prospective + " block holds at most "
                            + BlockTypes.maximumExercises(prospective) + " exercises");
        }
        PlanBlockExercise exercise =
                new PlanBlockExercise(planExerciseId, this, exerciseId, exercises.size(), targets);
        exercises.add(exercise);
        retype();
        OrderedChildren.reindex(exercises);
        return exercise;
    }

    /** Removes one exercise and retypes the block. A block left empty is deleted by its day. */
    public boolean removeExercise(UUID planExerciseId) {
        boolean removed = exercises.removeIf(exercise -> exercise.getId().equals(planExerciseId));
        if (removed) {
            retype();
            OrderedChildren.reindex(exercises);
        }
        return removed;
    }

    public boolean reorderExercises(List<UUID> requestedOrder) {
        return OrderedChildren.reorder(exercises, requestedOrder);
    }

    /**
     * Applies the block settings a client may change. A {@code null} leaves the current value in
     * place. Giving a circuit's rest inside the round to a block of two or more exercises makes it
     * a circuit, and taking it away makes it a superset again — docs/06 §6.3 draws exactly that
     * distinction between the two.
     */
    public void configure(
            @Nullable Integer newRounds,
            @Nullable Integer newRestAfterRoundSec,
            @Nullable Integer newRestInsideRoundSec,
            @Nullable String newNote,
            Supplier<UUID> identifiers
    ) {
        if (newRounds != null) {
            rounds = Ranges.required(newRounds, PlanLimits.MIN_ROUNDS, PlanLimits.MAX_ROUNDS, "rounds");
            exercises.forEach(exercise -> exercise.resizeSets(rounds, identifiers));
        }
        if (newRestAfterRoundSec != null) {
            restAfterRoundSec = Ranges.required(
                    newRestAfterRoundSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restAfterRoundSec");
        }
        if (newRestInsideRoundSec != null) {
            int value = Ranges.required(
                    newRestInsideRoundSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restInsideRoundSec");
            if (value > 0 && exercises.size() >= PlanLimits.MIN_BLOCKS_TO_MERGE) {
                type = BlockType.CIRCUIT;
                restInsideRoundSec = value;
            } else if (value > 0) {
                throw new IllegalArgumentException("Only a block of two or more exercises can be a circuit");
            } else {
                restInsideRoundSec = 0;
                if (type == BlockType.CIRCUIT) {
                    type = BlockTypes.bySize(exercises.size());
                }
            }
        }
        note = PlanText.optional(newNote, PlanLimits.MAX_NOTE_LENGTH, "note");
    }

    /**
     * Replaces the whole set list of one exercise. For a block that holds several exercises the
     * number of sets is the round count and cannot be set per exercise (docs/05 §5.5); a single
     * block has no such tie and its round count follows the list.
     */
    public boolean replaceSets(
            PlanBlockExercise exercise, List<PlannedSet> planned, Supplier<UUID> identifiers) {
        if (type == BlockType.SINGLE) {
            rounds = Ranges.required(planned.size(), PlanLimits.MIN_ROUNDS, PlanLimits.MAX_ROUNDS, "rounds");
        } else if (planned.size() != rounds) {
            return false;
        }
        exercise.replaceSets(planned, identifiers);
        return true;
    }

    public Optional<PlanBlockExercise> exercise(UUID planExerciseId) {
        return OrderedChildren.byId(exercises, planExerciseId);
    }

    public boolean containsExercise(UUID exerciseId) {
        return exercises.stream().anyMatch(exercise -> exercise.getExerciseId().equals(exerciseId));
    }

    public List<PlanBlockExercise> exercises() {
        return Collections.unmodifiableList(exercises);
    }

    public boolean isEmpty() {
        return exercises.isEmpty();
    }

    PlanBlock copyFor(PlanDay target, Supplier<UUID> identifiers) {
        PlanBlock copy = new PlanBlock(identifiers.get(), target, orderIndex, rounds, restAfterRoundSec);
        copy.type = type;
        copy.restInsideRoundSec = restInsideRoundSec;
        copy.note = note;
        for (PlanBlockExercise exercise : exercises) {
            copy.exercises.add(exercise.copyFor(copy, identifiers));
        }
        OrderedChildren.reindex(copy.exercises);
        return copy;
    }

    /** Adds a deep copy of an exercise that currently belongs to another block. */
    void adopt(PlanBlockExercise source, Supplier<UUID> identifiers) {
        PlanBlockExercise copy = source.copyFor(this, identifiers);
        exercises.add(copy);
        retype();
        OrderedChildren.reindex(exercises);
    }

    /** Detailed sets exist per round, so a change of round count carries them along. */
    void synchroniseSetsToRounds(Supplier<UUID> identifiers) {
        exercises.forEach(exercise -> exercise.resizeSets(rounds, identifiers));
    }

    void configureAfterMerge(int newRounds, int newRestAfterRoundSec) {
        rounds = Ranges.required(newRounds, PlanLimits.MIN_ROUNDS, PlanLimits.MAX_ROUNDS, "rounds");
        restAfterRoundSec = Ranges.required(
                newRestAfterRoundSec, PlanLimits.MIN_REST_SEC, PlanLimits.MAX_REST_SEC, "restAfterRoundSec");
    }

    @Override
    public void assignOrderIndex(int orderIndex) {
        this.orderIndex = Ranges.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
    }

    private void retype() {
        BlockType next = BlockTypes.forExerciseCount(type, exercises.size());
        if (next == type) {
            return;
        }
        type = next;
        if (!BlockTypes.allowsRestInsideRound(type)) {
            restInsideRoundSec = 0;
        }
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlanBlock block && id != null && id.equals(block.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PlanBlock{id=" + id + ", type=" + type + ", orderIndex=" + orderIndex + "}";
    }
}
