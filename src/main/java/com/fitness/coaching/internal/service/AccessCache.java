package com.fitness.coaching.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The cache behind the access check, and the most dangerous object in the codebase.
 *
 * <p>The question is asked on nearly every request above level 3, so it has to be cached. A stale
 * entry here is a trainer still reading a client's diary after the collaboration ended, which is
 * why this class is deliberately small enough to read in one sitting rather than delegated to a
 * library with its own opinions.
 *
 * <p>Two defences, and the second exists because the first can be forgotten:
 *
 * <ol>
 *   <li>every status transition evicts both keys, <strong>after the transaction commits</strong>
 *       — see {@link CoachingCacheEviction};</li>
 *   <li>every entry expires after sixty seconds anyway, so a missed eviction costs a minute rather
 *       than forever.</li>
 * </ol>
 *
 * <p>Negative answers are cached too. "No relation" is the common case and it is the answer that
 * protects the data, so leaving it uncached would mean the protective path is the slow one.
 *
 * <p>In-memory on purpose. A distributed cache here would add a second place for a stale entry to
 * hide and a network call to the hottest question in the application.
 */
@Component
@RequiredArgsConstructor
public class AccessCache {

    /** The safety net of docs/02 §2.4, not the mechanism. Eviction is the mechanism. */
    static final Duration TIME_TO_LIVE = Duration.ofSeconds(60);

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;

    boolean relation(UUID trainerId, UUID clientId, BooleanSupplier lookup) {
        return cached(relationKey(trainerId, clientId), lookup);
    }

    boolean anyTrainer(UUID clientId, BooleanSupplier lookup) {
        return cached(clientKey(clientId), lookup);
    }

    /** Asked once per conversation read, which under polling is the most frequent read there is. */
    boolean liveRelation(UUID trainerId, UUID clientId, BooleanSupplier lookup) {
        return cached(liveKey(trainerId, clientId), lookup);
    }

    /**
     * Drops everything that could have been affected by a change to this pair: the pair itself,
     * whether they are merely live, and the client's "do they have a trainer at all" answer.
     */
    public void evict(UUID trainerId, UUID clientId) {
        entries.remove(relationKey(trainerId, clientId));
        entries.remove(liveKey(trainerId, clientId));
        entries.remove(clientKey(clientId));
    }

    /** Used when a block or an account deletion touches an unknown number of relationships. */
    public void evictAll() {
        entries.clear();
    }

    int size() {
        return entries.size();
    }

    private boolean cached(String key, BooleanSupplier lookup) {
        Entry entry = entries.get(key);
        if (entry != null && entry.expiresAt().isAfter(clock.instant())) {
            return entry.granted();
        }
        boolean granted = lookup.getAsBoolean();
        entries.put(key, new Entry(granted, clock.instant().plus(TIME_TO_LIVE)));
        return granted;
    }

    private static String relationKey(UUID trainerId, UUID clientId) {
        return "r:" + trainerId + ':' + clientId;
    }

    private static String liveKey(UUID trainerId, UUID clientId) {
        return "l:" + trainerId + ':' + clientId;
    }

    private static String clientKey(UUID clientId) {
        return "c:" + clientId;
    }

    private record Entry(boolean granted, java.time.Instant expiresAt) {
    }
}
