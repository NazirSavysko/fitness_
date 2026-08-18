package com.fitness.media.internal.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The schedules of docs/21 §21.6: three daily jobs, nothing more.
 *
 * <p>Separate from {@link MediaRetentionService} so that what the jobs do can be tested by calling
 * it, without a clock, a scheduler or a wait. This class holds only the times.
 *
 * <p>They run in the small hours and staggered. The retention job and the warning job read the same
 * rows for opposite reasons, and running them at the same instant would have one deleting what the
 * other is announcing.
 */
@Component
@RequiredArgsConstructor
class MediaMaintenanceJobs {

    private final MediaRetentionService retention;

    /** Warn first, so nothing is announced as expiring and then found already gone. */
    @Scheduled(cron = "0 10 3 * * *")
    void warnAboutExpiringFiles() {
        retention.warnAboutExpiring();
    }

    @Scheduled(cron = "0 30 3 * * *")
    void deleteExpiredFiles() {
        retention.deleteExpired();
    }

    @Scheduled(cron = "0 50 3 * * *")
    void deleteAbandonedUploads() {
        retention.deleteAbandonedUploads();
    }
}
