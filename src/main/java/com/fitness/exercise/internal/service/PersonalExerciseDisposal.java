package com.fitness.exercise.internal.service;

import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.spi.ExerciseUsagePort;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The transactional steps of erasing one author's catalogue data (docs/21 §21.1).
 *
 * <p>A separate bean from {@link ErasedAuthorCleanup} because every method here needs a transaction
 * of its own, and {@code REQUIRES_NEW} on a method called from a sibling of the same bean goes
 * through {@code this} rather than the proxy — the annotation would be silently ignored.
 *
 * <p>Each step commits before the next begins, and that ordering is load-bearing. A starred exercise
 * and a catalogue proposal both key into {@code exercise} without a cascade, so they have to be
 * <em>committed</em> as gone before a delete of the exercise itself can succeed: a second transaction
 * cannot see the first one's uncommitted work and the delete would be refused every time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PersonalExerciseDisposal {

    private final ExerciseStore exercises;
    private final ExerciseSubmissionStore submissions;
    private final ExerciseUsagePort usage;
    private final Clock clock;

    /** The person's own catalogue data: what they starred and what they proposed. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OwnData removeOwnData(UUID userId) {
        return new OwnData(exercises.deleteFavouritesOf(userId), submissions.deleteAllOfAuthor(userId));
    }

    /**
     * Deletes one personal exercise unless something refers to it.
     *
     * <p>Returns {@code false} when the usage port reports it is recorded in a session or another
     * exercise lists it as an alternative. It <strong>throws</strong> when the delete is refused by a
     * foreign key instead — which is how use in a <em>programme</em> shows up, since {@code exercise}
     * sits below {@code plan} and cannot ask it anything.
     *
     * <p>The exception is deliberately not caught here. Catching it inside this method would leave
     * the transaction marked rollback-only, and the commit would then fail with an
     * {@code UnexpectedRollbackException} that takes the caller down with it. The caller catches.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean deleteIfUnused(UUID exerciseId) {
        Exercise exercise = exercises.findByIdForReference(exerciseId).orElse(null);
        if (exercise == null) {
            return false;
        }
        if (usage.isUsed(exerciseId) || exercises.hasInboundAlternativeReference(exerciseId)) {
            return false;
        }
        exercises.delete(exercise);
        return true;
    }

    /** Marks an exercise that has to stay because somebody else's data depends on it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markKept(UUID exerciseId) {
        exercises.findByIdForReference(exerciseId).ifPresent(exercise -> {
            exercise.markAuthorDeleted(clock.instant());
            exercises.save(exercise);
        });
    }

    /** How much of the person's own catalogue data there was. */
    public record OwnData(int favourites, int proposals) {
    }
}
