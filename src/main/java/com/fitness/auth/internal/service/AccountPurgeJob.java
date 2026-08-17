package com.fitness.auth.internal.service;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.6: once a day, accounts that asked to be deleted more than thirty days ago are erased.
 *
 * <p>This job is the only thing that publishes {@code AccountDeleted}, and that event is what makes
 * every other module drop the person's data. Without it the grace period never ends and a deletion
 * request is a promise the system quietly fails to keep.
 *
 * <p>Idempotent: {@link AccountDeletionService#finalizeDeletion} finalises each account in its own
 * transaction and reports whether it did anything, so re-running the same batch changes nothing and
 * publishes nothing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountPurgeJob {

    private final AccountDeletionService deletions;

    @Scheduled(cron = "0 40 3 * * *")
    public int purgeExpiredAccounts() {
        List<UUID> due = deletions.findAccountsDueForDeletion();
        int erased = 0;
        for (UUID accountId : due) {
            if (deletions.finalizeDeletion(accountId)) {
                erased++;
            }
        }
        if (erased > 0) {
            log.info("Erased {} account(s) whose {}-day grace period had expired",
                    erased, AccountDeletionService.GRACE_PERIOD.toDays());
        }
        return erased;
    }
}
