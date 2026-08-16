package com.fitness.workout.internal.service;

import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills in the metrics of sessions recorded before this task existed.
 *
 * <p>Safe to run more than once: recomputing a session from its own steps is deterministic, and a
 * person's records are thrown away and rebuilt from their sessions in date order, so
 * {@code achieved_at} ends up saying when the record was genuinely first set rather than when the
 * backfill happened to run.
 *
 * <p>This is also the method to call if session deletion is ever added — the records of everybody
 * whose session was removed have to be rebuilt exactly this way.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MetricsBackfillService {

    private static final int BATCH_SIZE = 100;

    private final WorkoutStore store;
    private final PersonalRecordService personalRecords;

    /**
     * @return how many sessions were recomputed and how many people had their records rebuilt
     */
    public BackfillReport run() {
        Set<UUID> touchedUsers = new LinkedHashSet<>();
        int sessions = 0;
        int page = 0;
        while (true) {
            List<UUID> batch = store.findRecordedSessionIds(page, BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            for (UUID sessionId : batch) {
                UUID userId = recompute(sessionId);
                if (userId != null) {
                    touchedUsers.add(userId);
                    sessions++;
                }
            }
            page++;
        }
        for (UUID userId : touchedUsers) {
            rebuildRecords(userId);
        }
        BackfillReport report = new BackfillReport(sessions, touchedUsers.size());
        log.info("Metrics backfill recomputed {} session(s) and rebuilt records for {} user(s)",
                report.sessions(), report.users());
        return report;
    }

    /** Recomputes one session from its own steps. Returns the owner, or null if there was nothing to do. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    UUID recompute(UUID sessionId) {
        WorkoutSession session = store.loadTree(sessionId).orElse(null);
        if (session == null || !session.getStatus().visible() || session.getStatus().open()) {
            return null;
        }
        session.recomputeStoredMetrics();
        store.flush();
        return session.getUserId();
    }

    /**
     * Throws away this person's records and rebuilds them by replaying their sessions oldest first,
     * so a record's date is the date it was actually set.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void rebuildRecords(UUID userId) {
        store.deletePersonalRecords(userId);
        store.flush();
        for (UUID sessionId : store.findRecordedSessionIdsOfUserOldestFirst(userId)) {
            store.loadTree(sessionId).ifPresent(personalRecords::applyFrom);
        }
        store.flush();
    }

    /** What the backfill touched. */
    public record BackfillReport(int sessions, int users) {
    }
}
