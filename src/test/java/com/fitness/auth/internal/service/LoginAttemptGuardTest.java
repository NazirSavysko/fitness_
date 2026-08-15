package com.fitness.auth.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginAttemptGuardTest {

    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");
    private static final String EMAIL = "member@example.test";
    private static final String ADDRESS = "203.0.113.7";

    @Test
    void lockoutTriggersAfterTenAccountFailuresAndReleasesAfterTheWindow() {
        MutableClock clock = new MutableClock(NOW);
        LoginAttemptGuard guard = new LoginAttemptGuard(clock);

        for (int attempt = 0; attempt < LoginAttemptGuard.MAX_ACCOUNT_FAILURES - 1; attempt++) {
            guard.recordFailure(EMAIL, ADDRESS);
        }
        assertThat(guard.isBlocked(EMAIL, ADDRESS)).isFalse();

        guard.recordFailure(EMAIL, ADDRESS);
        assertThat(guard.isBlocked(EMAIL, ADDRESS)).isTrue();

        clock.advance(LoginAttemptGuard.WINDOW.plusSeconds(1));
        assertThat(guard.isBlocked(EMAIL, ADDRESS)).isFalse();
    }

    @Test
    void aSuccessfulLoginClearsTheAccountCounter() {
        LoginAttemptGuard guard = new LoginAttemptGuard(Clock.fixed(NOW, ZoneOffset.UTC));
        for (int attempt = 0; attempt < LoginAttemptGuard.MAX_ACCOUNT_FAILURES; attempt++) {
            guard.recordFailure(EMAIL, null);
        }
        assertThat(guard.isBlocked(EMAIL, null)).isTrue();

        guard.recordSuccess(EMAIL);

        assertThat(guard.isBlocked(EMAIL, null)).isFalse();
    }

    /** Spreading the attempts over many addresses must not escape the per-address counter. */
    @Test
    void oneAddressIsBlockedAfterThirtyFailuresAcrossDifferentAccounts() {
        LoginAttemptGuard guard = new LoginAttemptGuard(Clock.fixed(NOW, ZoneOffset.UTC));

        for (int attempt = 0; attempt < LoginAttemptGuard.MAX_ADDRESS_FAILURES; attempt++) {
            guard.recordFailure("victim" + attempt + "@example.test", ADDRESS);
        }

        assertThat(guard.isBlocked("someone-else@example.test", ADDRESS)).isTrue();
        assertThat(guard.isBlocked("someone-else@example.test", "198.51.100.4")).isFalse();
    }

    @Test
    void theCounterIsCaseInsensitiveOnTheAddress() {
        LoginAttemptGuard guard = new LoginAttemptGuard(Clock.fixed(NOW, ZoneOffset.UTC));

        for (int attempt = 0; attempt < LoginAttemptGuard.MAX_ACCOUNT_FAILURES; attempt++) {
            guard.recordFailure(EMAIL.toUpperCase(java.util.Locale.ROOT), null);
        }

        assertThat(guard.isBlocked(EMAIL, null)).isTrue();
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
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
            return instant;
        }
    }
}
