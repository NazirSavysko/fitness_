package com.fitness.coaching.internal.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Drops the cached access answer <strong>after</strong> the transaction that changed the status has
 * committed.
 *
 * <p>This ordering is the whole point, and getting it wrong is subtle. Evicting inside the
 * transaction opens a window: a concurrent reader misses the cache, queries the database, still
 * sees the old committed row because our change has not landed yet, and writes the old answer back
 * into the cache. The eviction has already happened, so nothing removes it again, and the stale
 * entry survives until the time-to-live expires. Under {@link TransactionPhase#AFTER_COMMIT} the
 * new row is visible before the key disappears, so any repopulation reads the truth.
 *
 * <p>The same ordering makes a rollback safe for free: the event never fires, so a transaction that
 * failed leaves the cache exactly as it was — which is still correct, because nothing changed.
 */
@Component
@RequiredArgsConstructor
class CoachingCacheEviction {

    private final AccessCache cache;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onStatusChanged(RelationStatusChanged changed) {
        cache.evict(changed.trainerUserId(), changed.clientUserId());
    }
}
