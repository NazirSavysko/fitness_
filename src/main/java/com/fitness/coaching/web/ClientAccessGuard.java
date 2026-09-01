package com.fitness.coaching.web;

import com.fitness.coaching.api.CoachingFacade;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The one question every trainer-facing endpoint has to ask: <em>am I this person's active trainer,
 * right now?</em>
 *
 * <p>docs/49 §2 asks for a single guard because there are seven endpoints across four modules that
 * need it, and a check written seven times is a check that will be missing from one of them — and
 * that one is somebody's training diary handed to a stranger. It lives here because docs/20 §20.2
 * makes {@code coaching} the module that owns the answer and docs/02 §2.4 says the answer is
 * implemented exactly once.
 *
 * <p><strong>404, never 403.</strong> A 403 confirms that the identifier belongs to a real person; a
 * trainer walking identifiers must learn nothing at all. The message says the same thing whether the
 * client does not exist, is somebody else's, or ended the collaboration this morning.
 *
 * <p>Suspension is not access: {@link CoachingFacade#hasActiveRelation} is true only while the
 * relationship is {@code ACTIVE}, so a blocked trainer loses these screens as well as everything
 * else.
 */
@Component
@RequiredArgsConstructor
public class ClientAccessGuard {

    private final CoachingFacade coaching;

    public void requireActiveClient(UUID trainerId, UUID clientId) {
        if (!isActiveClient(trainerId, clientId)) {
            throw new NotFoundException(ErrorCode.CLIENT_NOT_VISIBLE, "No such client");
        }
    }

    /**
     * The same question without the refusal, for the bulk endpoint.
     *
     * <p>docs/49 §4.2: identifiers the caller has no right to are dropped from the answer rather
     * than reported, because reporting them tells the caller which identifiers exist.
     */
    public boolean isActiveClient(UUID trainerId, UUID clientId) {
        return !trainerId.equals(clientId) && coaching.hasActiveRelation(trainerId, clientId);
    }
}
