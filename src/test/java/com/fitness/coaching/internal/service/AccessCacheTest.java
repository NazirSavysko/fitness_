package com.fitness.coaching.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * The cache behind the access check. A stale entry here is a trainer reading a client's diary after
 * the collaboration ended, so both defences are pinned: eviction, and the sixty-second ceiling that
 * limits the damage if an eviction is ever missed.
 */
class AccessCacheTest {

    private static final Instant NOW = Instant.parse("2026-01-02T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID CLIENT = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    private final MovableClock clock = new MovableClock(NOW);
    private final AccessCache cache = new AccessCache(clock);

    @Test
    void anAnswerIsRememberedRatherThanLookedUpTwice() {
        AtomicInteger lookups = new AtomicInteger();

        assertThat(cache.relation(TRAINER, CLIENT, counting(lookups, true))).isTrue();
        assertThat(cache.relation(TRAINER, CLIENT, counting(lookups, true))).isTrue();

        assertThat(lookups.get()).as("the second call came from the cache").isEqualTo(1);
    }

    /** "No relation" is the common case and the answer that protects the data. */
    @Test
    void negativeAnswersAreCachedToo() {
        AtomicInteger lookups = new AtomicInteger();

        assertThat(cache.relation(TRAINER, CLIENT, counting(lookups, false))).isFalse();
        assertThat(cache.relation(TRAINER, CLIENT, counting(lookups, false))).isFalse();

        assertThat(lookups.get()).isEqualTo(1);
    }

    @Test
    void evictionMakesTheNextAnswerFreshImmediately() {
        cache.relation(TRAINER, CLIENT, () -> true);
        cache.anyTrainer(CLIENT, () -> true);

        cache.evict(TRAINER, CLIENT);

        // No sleep and no clock movement: the very next check asks the database again.
        assertThat(cache.relation(TRAINER, CLIENT, () -> false)).isFalse();
        assertThat(cache.anyTrainer(CLIENT, () -> false)).isFalse();
    }

    /** Evicting the pair also drops the client's "do they have a trainer at all" answer. */
    @Test
    void evictingAPairDropsBothKeys() {
        cache.relation(TRAINER, CLIENT, () -> true);
        cache.anyTrainer(CLIENT, () -> true);
        assertThat(cache.size()).isEqualTo(2);

        cache.evict(TRAINER, CLIENT);

        assertThat(cache.size()).isZero();
    }

    @Test
    void anEntryExpiresAfterSixtySecondsEvenIfNobodyEvictedIt() {
        assertThat(AccessCache.TIME_TO_LIVE).isEqualTo(Duration.ofSeconds(60));
        cache.relation(TRAINER, CLIENT, () -> true);

        clock.advance(Duration.ofSeconds(59));
        assertThat(cache.relation(TRAINER, CLIENT, () -> false))
                .as("still inside the window")
                .isTrue();

        clock.advance(Duration.ofSeconds(2));
        assertThat(cache.relation(TRAINER, CLIENT, () -> false))
                .as("the safety net caught a missed eviction")
                .isFalse();
    }

    @Test
    void evictAllClearsEverything() {
        cache.relation(TRAINER, CLIENT, () -> true);
        cache.anyTrainer(CLIENT, () -> true);

        cache.evictAll();

        assertThat(cache.size()).isZero();
    }

    private static java.util.function.BooleanSupplier counting(AtomicInteger lookups, boolean answer) {
        return () -> {
            lookups.incrementAndGet();
            return answer;
        };
    }

    private static final class MovableClock extends Clock {

        private Instant now;

        private MovableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
