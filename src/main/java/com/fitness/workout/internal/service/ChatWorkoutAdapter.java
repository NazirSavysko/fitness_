package com.fitness.workout.internal.service;

import com.fitness.chat.spi.WorkoutSessionPort;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers the questions {@code chat} declared, from the module that owns the sessions.
 *
 * <p>The dependency runs the right way round: {@code chat} sits below and knows nothing about this
 * class, while {@code workout} sits above and satisfies its port — the same arrangement
 * {@link WorkoutStatusAdapter} already has with {@code plan}.
 *
 * <p>Ownership only. Nothing here says what is inside a session, because a comment does not need to
 * know: it needs to know whose session it is hanging off, and that is all this answers.
 */
@Component
@RequiredArgsConstructor
public class ChatWorkoutAdapter implements WorkoutSessionPort {

    private final WorkoutStore store;

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> ownerOfSession(UUID workoutId) {
        return store.findById(workoutId)
                // docs/14 §14.4: a cancelled session is shown nowhere, so there is nothing to comment on.
                .filter(session -> session.getStatus().visible())
                .map(WorkoutSession::getUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> ownerOfVideo(UUID videoId) {
        return store.findVideoOwner(videoId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UUID> ownersOfSessions(Collection<UUID> workoutIds) {
        return store.findSessionOwners(workoutIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SessionCard> describeSession(UUID workoutId) {
        return store.findById(workoutId)
                .filter(session -> session.getStatus().visible())
                .map(session -> new SessionCard(
                        session.getId(), session.getUserId(),
                        session.getDayName(), session.getWorkoutDate()));
    }
}
