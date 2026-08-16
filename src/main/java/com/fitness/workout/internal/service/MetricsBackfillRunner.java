package com.fitness.workout.internal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Runs the backfill once, and only when asked for by name:
 *
 * <pre>SPRING_PROFILES_ACTIVE=metrics-backfill ./gradlew bootRun</pre>
 *
 * <p>Deliberately profile-guarded rather than fired on startup. A job that rewrites every recorded
 * session is not something that should happen because somebody restarted a pod.
 */
@Slf4j
@Component
@Profile("metrics-backfill")
@RequiredArgsConstructor
public class MetricsBackfillRunner implements ApplicationRunner {

    private final MetricsBackfillService backfill;

    @Override
    public void run(ApplicationArguments args) {
        log.info("Starting the metrics backfill");
        MetricsBackfillService.BackfillReport report = backfill.run();
        log.info("Metrics backfill finished: {} session(s), {} user(s)",
                report.sessions(), report.users());
    }
}
