package com.fitness.workout.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The activity half of the trainer's client list (docs/09 §9.4 step 1, docs/49 §4.2).
 *
 * <p>Deliberately a second call rather than part of the list itself. The list lives in
 * {@code coaching} at level 3 and this lives at level 7; merging them on the server would mean
 * {@code coaching} reaching upwards, which docs/49 §3 refuses outright. The screen makes two calls
 * and joins them, which docs/22 §22.1 calls returning entities rather than screens.
 *
 * <p>Identifiers the caller is not the active trainer of are <strong>dropped silently</strong>. An
 * error naming them would tell a trainer which identifiers belong to real people.
 */
@Service
@RequiredArgsConstructor
public class ClientActivityService {

    /** docs/49 §4.2. Long enough for any real client list, short enough not to be an export. */
    public static final int MAXIMUM_CLIENTS = 200;

    /** docs/09 §9.4: "тренировок за последние 7 дней". */
    private static final Duration WINDOW = Duration.ofDays(7);

    private final WorkoutStore store;
    private final Clock clock;

    /**
     * <p>Two statements for the whole screen and no more, whatever the length of the list: one that
     * asks which of these people the caller may see, and one that reads the activity of those.
     * Neither grows with the number of clients.
     *
     * @param maySee answers which of a list of clients the caller is the active trainer of. A bulk
     *               question rather than a predicate per client, because the per-client form is
     *               where an endpoint like this quietly becomes N+1; supplied by the caller so this
     *               module never has to hold the access rule itself
     */
    @Transactional(readOnly = true)
    public List<ClientActivityView> activityOf(
            UUID trainerId,
            Collection<UUID> clientIds,
            BiFunction<UUID, Collection<UUID>, Set<UUID>> maySee) {
        if (clientIds.size() > MAXIMUM_CLIENTS) {
            throw new BadRequestException(
                    ErrorCode.VALIDATION_FAILED,
                    "At most " + MAXIMUM_CLIENTS + " clients may be asked about at once");
        }
        Set<UUID> allowed = maySee.apply(trainerId, clientIds);
        // The caller's own order, kept, and their duplicates collapsed.
        Set<UUID> visible = new LinkedHashSet<>();
        for (UUID clientId : clientIds) {
            if (allowed.contains(clientId)) {
                visible.add(clientId);
            }
        }
        if (visible.isEmpty()) {
            return List.of();
        }

        Instant now = clock.instant();
        Map<UUID, WorkoutStore.ClientActivity> recent = store.activitySince(visible, now.minus(WINDOW));

        List<ClientActivityView> answer = new ArrayList<>(visible.size());
        for (UUID clientId : visible) {
            WorkoutStore.ClientActivity window = recent.get(clientId);
            answer.add(new ClientActivityView(
                    clientId,
                    window == null ? 0 : window.sessions(),
                    window == null ? BigDecimal.ZERO : window.tonnageKg(),
                    window == null ? null : window.lastWorkoutAt()));
        }
        return List.copyOf(answer);
    }

    /**
     * What the trainer reads beside each client's name.
     *
     * <p>Counts and a date. There is nothing here that says what anybody did — docs/09 §9.4 puts
     * that behind the client card, one deliberate click further in.
     *
     * @param lastWorkoutAt when they last trained at all, or {@code null} if they never have
     */
    public record ClientActivityView(
            UUID clientId,
            int sessionsLast7Days,
            BigDecimal tonnageLast7DaysKg,
            @Nullable Instant lastWorkoutAt
    ) {
    }
}
