package com.fitness.plan.internal.domain;

import com.fitness.plan.api.BlockType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * The template of one training session inside a programme. A day is a template and a workout is a
 * fact; changing a day never touches a workout that has already happened (docs/05 §5.1).
 *
 * <p>Merging and splitting live here because both rewrite the day's block list, and the day is the
 * only place that can keep that list contiguous.
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "plan_day")
public class PlanDay implements OrderedChild {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private TrainingPlan plan;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Nullable
    @Column(name = "note", length = 1000)
    private String note;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "day", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<PlanBlock> blocks = new ArrayList<>();

    protected PlanDay() {
    }

    PlanDay(UUID id, TrainingPlan plan, String name, int orderIndex, @Nullable String note) {
        this.id = Objects.requireNonNull(id, "id");
        this.plan = Objects.requireNonNull(plan, "plan");
        this.name = PlanText.required(name, PlanLimits.MAX_NAME_LENGTH, "name");
        this.orderIndex = Ranges.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
        this.note = PlanText.optional(note, PlanLimits.MAX_NOTE_LENGTH, "note");
    }

    public void rename(String newName, @Nullable String newNote) {
        this.name = PlanText.required(newName, PlanLimits.MAX_NAME_LENGTH, "name");
        this.note = PlanText.optional(newNote, PlanLimits.MAX_NOTE_LENGTH, "note");
    }

    /** docs/05 §5.5: adding an exercise creates a block of type {@code SINGLE} around it. */
    public PlanBlock addSingleBlock(
            UUID blockId,
            UUID planExerciseId,
            UUID exerciseId,
            ExerciseTargets targets,
            int rounds,
            int restAfterRoundSec
    ) {
        PlanBlock block = new PlanBlock(blockId, this, blocks.size(), rounds, restAfterRoundSec);
        block.addExercise(planExerciseId, exerciseId, targets);
        blocks.add(block);
        OrderedChildren.reindex(blocks);
        return block;
    }

    public Optional<PlanBlock> block(UUID blockId) {
        return OrderedChildren.byId(blocks, blockId);
    }

    public Optional<PlanBlockExercise> exercise(UUID planExerciseId) {
        return blocks.stream()
                .map(block -> block.exercise(planExerciseId))
                .flatMap(Optional::stream)
                .findFirst();
    }

    public boolean removeBlock(UUID blockId) {
        boolean removed = blocks.removeIf(block -> block.getId().equals(blockId));
        if (removed) {
            OrderedChildren.reindex(blocks);
        }
        return removed;
    }

    /** Removes one exercise, and with it the block if that was the last exercise it held. */
    public boolean removeExercise(UUID planExerciseId) {
        for (PlanBlock block : List.copyOf(blocks)) {
            if (!block.removeExercise(planExerciseId)) {
                continue;
            }
            if (block.isEmpty()) {
                blocks.remove(block);
            }
            OrderedChildren.reindex(blocks);
            return true;
        }
        return false;
    }

    public boolean reorderBlocks(List<UUID> requestedOrder) {
        return OrderedChildren.reorder(blocks, requestedOrder);
    }

    public Optional<PlanBlock> duplicateBlock(UUID blockId, Supplier<UUID> identifiers) {
        return block(blockId).map(source -> {
            PlanBlock copy = source.copyFor(this, identifiers);
            blocks.add(blocks.indexOf(source) + 1, copy);
            OrderedChildren.reindex(blocks);
            return copy;
        });
    }

    /**
     * docs/05 §5.5: several blocks become one. The result takes the earliest position of its
     * sources, holds their exercises in the requested order, and derives its type from how many
     * there are. The sources are gone afterwards.
     */
    public MergeOutcome merge(
            List<UUID> blockIds,
            @Nullable Integer rounds,
            @Nullable Integer restAfterRoundSec,
            Supplier<UUID> identifiers
    ) {
        if (blockIds.size() < PlanLimits.MIN_BLOCKS_TO_MERGE) {
            return new MergeOutcome.TooFewBlocks(blockIds.size());
        }
        LinkedHashSet<UUID> requested = new LinkedHashSet<>();
        for (UUID blockId : blockIds) {
            if (!requested.add(blockId)) {
                return new MergeOutcome.RepeatedBlock(blockId);
            }
        }
        List<PlanBlock> sources = new ArrayList<>(blockIds.size());
        for (UUID blockId : blockIds) {
            PlanBlock source = block(blockId).orElse(null);
            if (source == null) {
                return new MergeOutcome.UnknownBlock(blockId);
            }
            if (source.getType() != BlockType.SINGLE) {
                return new MergeOutcome.NotASingleBlock(blockId, source.getType());
            }
            sources.add(source);
        }

        LinkedHashSet<UUID> exerciseIds = new LinkedHashSet<>();
        for (PlanBlock source : sources) {
            for (PlanBlockExercise exercise : source.exercises()) {
                if (!exerciseIds.add(exercise.getExerciseId())) {
                    return new MergeOutcome.DuplicateExercise(exercise.getExerciseId());
                }
            }
        }
        BlockType prospective = BlockTypes.bySize(exerciseIds.size());
        int limit = BlockTypes.maximumExercises(prospective);
        if (exerciseIds.size() > limit) {
            return new MergeOutcome.TooManyExercises(exerciseIds.size(), limit);
        }

        PlanBlock first = sources.getFirst();
        int mergedRounds = rounds == null ? first.getRounds() : rounds;
        int mergedRest = restAfterRoundSec == null ? first.getRestAfterRoundSec() : restAfterRoundSec;
        int position = sources.stream().mapToInt(PlanBlock::getOrderIndex).min().orElse(0);

        PlanBlock merged = new PlanBlock(identifiers.get(), this, position, mergedRounds, mergedRest);
        for (PlanBlock source : sources) {
            for (PlanBlockExercise exercise : source.exercises()) {
                merged.adopt(exercise, identifiers);
            }
        }
        merged.configureAfterMerge(mergedRounds, mergedRest);
        merged.synchroniseSetsToRounds(identifiers);

        blocks.removeAll(sources);
        blocks.add(insertionIndexFor(position), merged);
        OrderedChildren.reindex(blocks);
        return new MergeOutcome.Merged(merged);
    }

    /** The reverse of a merge: one block becomes N single blocks in place, in order. */
    public SplitOutcome split(PlanBlock source, Supplier<UUID> identifiers) {
        if (!BlockTypes.splittable(source.getType())) {
            return new SplitOutcome.NotSplittable(source.getType());
        }
        int position = source.getOrderIndex();
        List<PlanBlock> created = new ArrayList<>(source.exercises().size());
        for (PlanBlockExercise exercise : source.exercises()) {
            PlanBlock single = new PlanBlock(
                    identifiers.get(), this, position + created.size(),
                    source.getRounds(), source.getRestAfterRoundSec());
            single.adopt(exercise, identifiers);
            created.add(single);
        }
        blocks.remove(source);
        blocks.addAll(insertionIndexFor(position), created);
        OrderedChildren.reindex(blocks);
        return new SplitOutcome.Split(created);
    }

    public List<PlanBlock> blocks() {
        return Collections.unmodifiableList(blocks);
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }

    public int exerciseCount() {
        return blocks.stream().mapToInt(block -> block.exercises().size()).sum();
    }

    PlanDay copyFor(TrainingPlan target, Supplier<UUID> identifiers) {
        PlanDay copy = new PlanDay(identifiers.get(), target, name, orderIndex, note);
        for (PlanBlock block : blocks) {
            copy.blocks.add(block.copyFor(copy, identifiers));
        }
        OrderedChildren.reindex(copy.blocks);
        return copy;
    }

    @Override
    public void assignOrderIndex(int orderIndex) {
        this.orderIndex = Ranges.required(orderIndex, 0, Integer.MAX_VALUE, "orderIndex");
    }

    private int insertionIndexFor(int position) {
        return (int) blocks.stream().filter(block -> block.getOrderIndex() < position).count();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlanDay day && id != null && id.equals(day.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "PlanDay{id=" + id + ", name=" + name + ", orderIndex=" + orderIndex + "}";
    }
}
