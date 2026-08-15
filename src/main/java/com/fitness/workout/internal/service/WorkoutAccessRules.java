package com.fitness.workout.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.spi.CoachingPort;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * docs/02 §2.3 and docs/07 §7.7.
 *
 * <p>A person owns their sessions outright. A trainer with an active relationship may
 * <em>read</em> a client's session and nothing more — never edit a result, never add a set. Access
 * disappears the moment the relationship ends, which is why nothing is cached here: the cache lives
 * in {@code coaching}, the only module that knows when to drop it.
 */
@Component
@RequiredArgsConstructor
public class WorkoutAccessRules {

    private final CurrentUserProvider currentUsers;
    private final CoachingPort coaching;

    public CurrentUser requireVerifiedUser() {
        CurrentUser user = currentUsers.requireCurrentUser();
        if (!user.emailVerified()) {
            throw new ForbiddenException(ErrorCode.EMAIL_NOT_VERIFIED, "A verified email address is required");
        }
        return user;
    }

    public boolean canRead(WorkoutSession session, UUID requesterId) {
        if (session.ownedBy(requesterId)) {
            return true;
        }
        return coaching.isActiveTrainerOf(requesterId, session.getUserId());
    }

    /** An unknown session and a session belonging to somebody else are the same answer. */
    public void requireReadable(WorkoutSession session, UUID requesterId) {
        if (!canRead(session, requesterId)) {
            throw WorkoutErrors.sessionNotFound();
        }
    }

    /**
     * Writing is the owner's alone. A trainer reaching for a client's session is told it does not
     * exist rather than that they are not allowed, for the same reason as everywhere else here.
     */
    public void requireWritable(WorkoutSession session, UUID requesterId) {
        if (!session.ownedBy(requesterId)) {
            throw WorkoutErrors.sessionNotFound();
        }
    }

    /** docs/11 §11.2: without an active trainer there is nobody to show a video to. */
    public void requireActiveTrainerFor(UUID userId) {
        if (!coaching.hasActiveTrainer(userId)) {
            throw new ForbiddenException(
                    ErrorCode.WORKOUT_VIDEO_REQUIRES_TRAINER,
                    "A video can only be recorded while a trainer is there to watch it");
        }
    }
}
