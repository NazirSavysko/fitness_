package com.fitness.coaching.internal.service;

import com.fitness.coaching.internal.repository.CoachingStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.6: once a day, requests nobody answered for thirty days expire.
 *
 * <p>Idempotent by construction — each request is expired in its own transaction and a request that
 * is no longer waiting for an answer simply reports that nothing was done, so a second run of the
 * same batch changes nothing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiredRequestJob {

    private static final int BATCH_SIZE = 200;

    private final CoachingStore store;
    private final CoachingService coaching;
    private final Clock clock;

    @Scheduled(cron = "0 20 3 * * *")
    public int expireStaleRequests() {
        Instant cutoff = clock.instant().minus(CoachingService.REQUEST_LIFETIME);
        List<UUID> stale = store.findExpiredRequestIds(cutoff, BATCH_SIZE);
        int expired = 0;
        for (UUID relationId : stale) {
            if (coaching.expire(relationId)) {
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Expired {} request(s) unanswered for more than {} days",
                    expired, CoachingService.REQUEST_LIFETIME.toDays());
        }
        return expired;
    }
}
