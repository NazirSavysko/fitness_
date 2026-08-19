package com.fitness.chat.internal.service;

import com.fitness.chat.internal.domain.ReferenceType;
import com.fitness.chat.spi.WorkoutSessionPort;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Turns {@code (refType, refId)} into something a person can read.
 *
 * <p>docs/10 §10.1 asks for a card, not an identifier: "look at Tuesday's session" is a sentence,
 * {@code 8f3c…} is not. The label is resolved at read time rather than copied into the message,
 * because a session renamed after the message was sent should still be findable by the name it has
 * now.
 *
 * <p>Sessions are resolved through this module's own port, since {@code workout} sits above it.
 * Exercises are read straight from {@code exercise}, which sits below — an inverted port there would
 * be ceremony protecting nothing.
 */
@Component
@RequiredArgsConstructor
class ReferenceResolver {

    private final WorkoutSessionPort workouts;
    private final ExerciseFacade exercises;

    /**
     * Refuses a reference that points at nothing, or at a session belonging to somebody outside this
     * conversation. Without the second check a message is a way of asking "does session X exist and
     * whose is it?", one identifier at a time.
     */
    void validate(ReferenceType refType, @Nullable UUID refId, java.util.Set<UUID> participants) {
        switch (refType) {
            case NONE -> {
                // Nothing to point at, nothing to check.
            }
            case WORKOUT -> {
                UUID owner = workouts.ownerOfSession(requireTarget(refId))
                        .orElseThrow(() -> ChatErrors.invalidReference("That session was not found"));
                if (!participants.contains(owner)) {
                    throw ChatErrors.invalidReference("That session was not found");
                }
            }
            case EXERCISE -> {
                if (exercises.findById(requireTarget(refId)).isEmpty()) {
                    throw ChatErrors.invalidReference("That exercise was not found");
                }
            }
        }
    }

    /**
     * Resolves a whole page's references at once.
     *
     * <p>Exercises go through {@code findAllById} in one call rather than one lookup each. A page of
     * fifty messages discussing the same three exercises must not be fifty trips across a module
     * boundary — and the loop that would cause it is invisible until the page is full.
     *
     * <p>Sessions are asked for one at a time because a card carries a date and a name that only the
     * session itself has, and a message referencing a session is rare enough that a page holds one
     * or two. If that ever stops being true, the port grows a bulk method the same way.
     */
    Map<UUID, ChatViews.Reference> describe(Map<UUID, ReferenceType> targets) {
        Set<UUID> exerciseIds = new LinkedHashSet<>();
        targets.forEach((targetId, refType) -> {
            if (refType == ReferenceType.EXERCISE) {
                exerciseIds.add(targetId);
            }
        });
        Map<UUID, ExerciseSummary> catalogue = exerciseIds.isEmpty()
                ? Map.of()
                : exercises.findAllById(exerciseIds);

        Map<UUID, ChatViews.Reference> described = new HashMap<>(targets.size());
        targets.forEach((targetId, refType) -> {
            switch (refType) {
                case NONE -> {
                    // Not reachable: only messages that carry a reference are collected.
                }
                case WORKOUT -> workouts.describeSession(targetId).ifPresentOrElse(
                        card -> described.put(targetId, new ChatViews.Reference(
                                ReferenceType.WORKOUT, targetId, card.dayName(), card.workoutDate())),
                        // A session deleted since the message was sent still renders, without a label.
                        () -> described.put(targetId, new ChatViews.Reference(
                                ReferenceType.WORKOUT, targetId, null, null)));
                case EXERCISE -> described.put(targetId, new ChatViews.Reference(
                        ReferenceType.EXERCISE, targetId,
                        catalogue.containsKey(targetId) ? catalogue.get(targetId).name() : null,
                        null));
            }
        });
        return Map.copyOf(described);
    }

    private static UUID requireTarget(@Nullable UUID refId) {
        if (refId == null) {
            throw ChatErrors.invalidReference("A reference needs something to point at");
        }
        return refId;
    }
}
