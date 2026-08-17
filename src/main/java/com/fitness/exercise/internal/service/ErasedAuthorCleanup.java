package com.fitness.exercise.internal.service;

import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.service.PersonalExerciseDisposal.OwnData;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * What happens to a person's catalogue data when their account is erased (docs/21 §21.1).
 *
 * <p>The rule has two halves and the second is the one that matters:
 *
 * <ul>
 *   <li>personal exercises nothing refers to are deleted outright;
 *   <li>personal exercises that reached somebody else's programme or training history are
 *       <em>kept</em> and marked, because deleting them would tear rows out of another person's
 *       history — precisely what docs/04 §4.7 forbids.
 * </ul>
 *
 * <p>Deciding which half applies is only partly a question this module can answer.
 * {@code ExerciseUsagePort} covers recorded sessions; use in a programme is invisible from here and
 * arrives as a refused delete from the foreign key. So both outcomes are handled, each exercise in a
 * transaction of its own, and one exercise that turns out to be in use never abandons the rest.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ErasedAuthorCleanup {

    private final ExerciseStore exercises;
    private final PersonalExerciseDisposal disposal;

    public Outcome cleanUp(UUID userId) {
        OwnData own = disposal.removeOwnData(userId);
        List<UUID> owned = exercises.findCustomIdsOwnedBy(userId);
        int deleted = 0;
        int kept = 0;
        for (UUID exerciseId : owned) {
            if (dispose(exerciseId)) {
                deleted++;
            } else {
                kept++;
            }
        }
        return new Outcome(own.favourites(), own.proposals(), deleted, kept);
    }

    /**
     * @return true if the exercise was deleted, false if it had to be kept and was marked
     */
    private boolean dispose(UUID exerciseId) {
        try {
            if (disposal.deleteIfUnused(exerciseId)) {
                return true;
            }
        } catch (DataIntegrityViolationException stillReferenced) {
            log.debug("Exercise {} is referenced by a programme and is kept", exerciseId);
        }
        disposal.markKept(exerciseId);
        return false;
    }

    /** What the cleanup did, for the log. */
    public record Outcome(int favourites, int proposals, int deleted, int kept) {

        public boolean touchedAnything() {
            return favourites > 0 || proposals > 0 || deleted > 0 || kept > 0;
        }
    }
}
