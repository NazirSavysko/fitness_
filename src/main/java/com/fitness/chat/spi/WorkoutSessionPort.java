package com.fitness.chat.spi;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The little this module needs to know about recorded sessions.
 *
 * <p>A comment belongs to somebody's session, so before anyone may write one this module has to
 * learn whose session it is. The brief says to ask {@code workout} through its facade — but
 * {@code workout} is level 7 and {@code chat} is level 6, and calling upwards is the one thing
 * docs/20 §20.3 does not bend on. So the question is declared here and {@code workout} answers it,
 * exactly as {@code plan} already does with {@code WorkoutStatusPort}. The dependency runs
 * downwards and nothing in {@code chat} knows that {@code workout} exists.
 */
public interface WorkoutSessionPort {

    /** Whose session this is. Empty when there is no such session, or it is cancelled. */
    Optional<UUID> ownerOfSession(UUID workoutId);

    /** Whose video this is — the owner of the session the set it hangs off belongs to. */
    Optional<UUID> ownerOfVideo(UUID videoId);

    /**
     * Owners for a list of sessions in one call. Sessions that do not exist are absent from the
     * map rather than mapped to null, so a caller cannot tell "no such session" from "not yours".
     */
    Map<UUID, UUID> ownersOfSessions(Collection<UUID> workoutIds);

    /** Enough to render a reference as a card rather than a raw identifier (docs/10 §10.1). */
    Optional<SessionCard> describeSession(UUID workoutId);

    record SessionCard(UUID workoutId, UUID ownerUserId, String dayName, LocalDate workoutDate) {
    }
}
