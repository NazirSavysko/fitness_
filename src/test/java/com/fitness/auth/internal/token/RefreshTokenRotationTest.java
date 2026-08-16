package com.fitness.auth.internal.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.domain.AuthSession;
import com.fitness.auth.internal.domain.RefreshToken;
import com.fitness.auth.internal.repository.AuthSessionRepository;
import com.fitness.auth.internal.repository.RefreshTokenRepository;
import com.fitness.auth.internal.security.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Rotation and theft detection. The interesting property is not that a valid token works, but that
 * a token can only ever work once — including when two requests present it at the same moment.
 */
class RefreshTokenRotationTest {

    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();

    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final JwtIssuer jwtIssuer = mock(JwtIssuer.class);
    private RefreshTokenService service;
    private AuthSession session;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties(
                "fitness-app", "fitness-api", Duration.ofMinutes(15), Duration.ofDays(30),
                "./keys/app-private.pem", "./keys/app-public.pem", "", "", false);
        service = new RefreshTokenService(
                refreshTokens, sessions, jwtIssuer, properties, Clock.fixed(NOW, ZoneOffset.UTC));
        session = AuthSession.start(SESSION_ID, ACCOUNT_ID, "127.0.0.1", "JUnit", NOW);
        when(sessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(sessions.save(any(AuthSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(refreshTokens.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtIssuer.issueAccessToken(any(), any(), anyBoolean(), any())).thenReturn("access-token");
    }

    @Test
    void rotation_issuesANewPairAndSpendsThePresentedToken() {
        String presented = presentUnusedToken();
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(1);

        RefreshOutcome outcome = service.rotate(presented, account(true));

        assertThat(outcome).isInstanceOf(RefreshOutcome.Rotated.class);
        RefreshOutcome.Rotated rotated = (RefreshOutcome.Rotated) outcome;
        assertThat(rotated.tokens().refreshToken()).isNotEqualTo(presented);
        assertThat(rotated.tokens().accessToken()).isEqualTo("access-token");
        verify(refreshTokens).markUsed(any(UUID.class), eq(NOW));
        assertThat(session.isActive()).isTrue();
    }

    @Test
    void replayingASpentToken_revokesTheWholeSession() {
        String presented = presentUsedToken();

        RefreshOutcome outcome = service.rotate(presented, account(true));

        assertThat(outcome).isInstanceOf(RefreshOutcome.Reused.class);
        assertThat(session.isActive()).isFalse();
        verify(refreshTokens).markAllUsedForSession(SESSION_ID, NOW);
    }

    /**
     * Two parallel refreshes of the same token: the database claims it for one caller, the other
     * updates zero rows. The loser must be treated as a replay, not retried into a second pair.
     */
    @Test
    void twoParallelRefreshes_produceExactlyOneWinner() {
        String presented = presentUnusedToken();
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(1, 0);

        RefreshOutcome first = service.rotate(presented, account(true));
        RefreshOutcome second = service.rotate(presented, account(true));

        assertThat(first).isInstanceOf(RefreshOutcome.Rotated.class);
        assertThat(second).isInstanceOf(RefreshOutcome.Reused.class);
        assertThat(session.isActive()).isFalse();
    }

    @Test
    void tokenOfARevokedSession_isRejected() {
        String presented = presentUnusedToken();
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(1);
        session.revoke(NOW);

        assertThat(service.rotate(presented, account(true)))
                .isInstanceOf(RefreshOutcome.SessionRevoked.class);
    }

    @Test
    void expiredToken_isRejected() {
        String raw = SecretTokens.generate();
        RefreshToken token = RefreshToken.issue(
                UUID.randomUUID(), SESSION_ID, SecretTokens.hash(raw),
                NOW.minus(Duration.ofDays(60)), NOW.minus(Duration.ofDays(30)));
        when(refreshTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(1);

        assertThat(service.rotate(raw, account(true))).isInstanceOf(RefreshOutcome.Expired.class);
    }

    @Test
    void blockedAccount_cannotRefreshAndLosesTheSession() {
        String presented = presentUnusedToken();
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(1);

        RefreshOutcome outcome = service.rotate(presented, account(false));

        assertThat(outcome).isInstanceOf(RefreshOutcome.AccountNotAllowed.class);
        assertThat(session.isActive()).isFalse();
    }

    private String presentUnusedToken() {
        String raw = SecretTokens.generate();
        RefreshToken token = RefreshToken.issue(
                UUID.randomUUID(), SESSION_ID, SecretTokens.hash(raw), NOW, NOW.plus(Duration.ofDays(30)));
        when(refreshTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        return raw;
    }

    private String presentUsedToken() {
        String raw = SecretTokens.generate();
        RefreshToken token = RefreshToken.issue(
                UUID.randomUUID(), SESSION_ID, SecretTokens.hash(raw), NOW, NOW.plus(Duration.ofDays(30)));
        when(refreshTokens.findByTokenHash(any())).thenReturn(Optional.of(token));
        when(refreshTokens.markUsed(any(UUID.class), eq(NOW))).thenReturn(0);
        return raw;
    }

    private static RefreshTokenService.AccountView account(boolean allowed) {
        return new RefreshTokenService.AccountView(
                ACCOUNT_ID,
                "member@example.test",
                true,
                Set.of(ApplicationRole.USER),
                allowed,
                allowed ? null : "abuse");
    }
}
