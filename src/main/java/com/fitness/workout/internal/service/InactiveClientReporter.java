package com.fitness.workout.internal.service;

import com.fitness.coaching.api.ActiveCoaching;
import com.fitness.coaching.api.CoachingFacade;
import com.fitness.workout.api.event.ClientInactive;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * docs/21 §21.6: once a day, a trainer is told which of their clients has not trained for a week.
 *
 * <p>The job lives here rather than in {@code coaching}, where the first version of the documentation
 * put it. {@code coaching} is at level 3 and {@code workout} at level 7, so {@code coaching} has no
 * way to find out when anybody last trained — the rule as originally written could not be built.
 * Turning it around works: {@code workout} may ask {@code coaching} for the live pairs, and that is a
 * permitted direction (docs/20 §20.3).
 *
 * <p>Two queries whatever the number of clients: the pairs, then the last session date for all of
 * them at once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InactiveClientReporter {

    /** docs/12 §12.1: "the client has not trained for 7 days". */
    static final Duration SILENCE = Duration.ofDays(7);

    private final CoachingFacade coaching;
    private final WorkoutStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Scheduled(cron = "0 50 3 * * *")
    @Transactional(readOnly = true)
    public int reportInactiveClients() {
        List<ActiveCoaching> pairs = coaching.activeRelations();
        if (pairs.isEmpty()) {
            return 0;
        }
        Instant now = clock.instant();
        Instant cutoff = now.minus(SILENCE);
        Map<UUID, Instant> lastTrained = store.lastWorkoutAt(
                pairs.stream().map(ActiveCoaching::clientUserId).distinct().toList());

        int reported = 0;
        for (ActiveCoaching pair : pairs) {
            Instant last = lastTrained.get(pair.clientUserId());
            if (last != null && last.isAfter(cutoff)) {
                continue;
            }
            events.publishEvent(new ClientInactive(
                    UUID.randomUUID(),
                    pair.trainerUserId(),
                    pair.clientUserId(),
                    last,
                    now.atZone(ZoneOffset.UTC).toLocalDate(),
                    now));
            reported++;
        }
        if (reported > 0) {
            log.info("Reported {} client(s) who have not trained for {} days",
                    reported, SILENCE.toDays());
        }
        return reported;
    }
}
