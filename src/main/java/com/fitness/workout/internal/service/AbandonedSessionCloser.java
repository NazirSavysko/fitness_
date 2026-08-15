package com.fitness.workout.internal.service;

import com.fitness.workout.internal.domain.WorkoutLimits;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.6: once an hour, sessions running for more than twelve hours are closed. Without this
 * a session somebody forgot to finish would block every future one forever (docs/07 §7.7).
 *
 * <p>The sets recorded before the cut-off are kept and counted, exactly as on a normal finish.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AbandonedSessionCloser {

    private static final int BATCH_SIZE = 200;

    private final WorkoutStore store;
    private final SessionAbandonment abandonment;
    private final Clock clock;

    @Scheduled(cron = "0 5 * * * *")
    public int closeAbandonedSessions() {
        Instant cutoff = clock.instant().minus(WorkoutLimits.ABANDON_AFTER);
        List<UUID> stale = store.findStaleSessionIds(cutoff, BATCH_SIZE);
        int closed = 0;
        for (UUID sessionId : stale) {
            if (abandonment.close(sessionId)) {
                closed++;
            }
        }
        if (closed > 0) {
            log.info("Closed {} session(s) abandoned for more than {} hours",
                    closed, WorkoutLimits.ABANDON_AFTER.toHours());
        }
        return closed;
    }
}
