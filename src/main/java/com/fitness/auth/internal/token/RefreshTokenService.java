package com.fitness.auth.internal.token;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.domain.AuthSession;
import com.fitness.auth.internal.domain.RefreshToken;
import com.fitness.auth.internal.repository.AuthSessionRepository;
import com.fitness.auth.internal.repository.RefreshTokenRepository;
import com.fitness.auth.internal.security.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues and rotates refresh tokens.
 *
 * <p>Two rules carry the security here. A token is spent the moment it is used, claimed with a
 * conditional update so that concurrent refreshes cannot both win. And a token presented twice
 * revokes its entire session: whoever presents it second — the thief or the owner — is evidence
 * that the value leaked.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokens;
    private final AuthSessionRepository sessions;
    private final JwtIssuer jwtIssuer;
    private final AuthProperties properties;
    private final Clock clock;

    /** Starts a session and issues the first pair. */
    @Transactional
    public IssuedTokenPair startSession(
            UUID accountId,
            String email,
            boolean emailVerified,
            Set<ApplicationRole> roles,
            @Nullable String ipAddress,
            @Nullable String userAgent) {
        Instant now = clock.instant();
        AuthSession session = sessions.save(
                AuthSession.start(UUID.randomUUID(), accountId, ipAddress, userAgent, now));
        return issuePair(session, accountId, email, emailVerified, roles, now);
    }

    /**
     * Rotates a presented token. The caller decides what each outcome means to the client; this
     * method never returns a new pair together with a revoked session.
     */
    @Transactional
    public RefreshOutcome rotate(String presentedToken, AccountView account) {
        Instant now = clock.instant();
        Optional<RefreshToken> found = refreshTokens.findByTokenHash(SecretTokens.hash(presentedToken));
        if (found.isEmpty()) {
            return new RefreshOutcome.Unknown();
        }
        RefreshToken token = found.get();
        AuthSession session = sessions.findById(token.getSessionId()).orElse(null);
        if (session == null) {
            return new RefreshOutcome.Unknown();
        }
        if (token.isUsed() || refreshTokens.markUsed(token.getId(), now) == 0) {
            revokeSession(session, now);
            log.warn("A spent refresh token was presented for session {}; the session was revoked",
                    session.getId());
            return new RefreshOutcome.Reused(session.getId());
        }
        if (!session.isActive()) {
            return new RefreshOutcome.SessionRevoked();
        }
        if (token.isExpired(now)) {
            return new RefreshOutcome.Expired();
        }
        if (!session.getAccountId().equals(account.accountId())) {
            revokeSession(session, now);
            return new RefreshOutcome.Unknown();
        }
        if (!account.canAuthenticate()) {
            revokeSession(session, now);
            return new RefreshOutcome.AccountNotAllowed(account.blockedReason());
        }
        session.touch(now);
        return new RefreshOutcome.Rotated(issuePair(
                session, account.accountId(), account.email(), account.emailVerified(), account.roles(), now));
    }

    @Transactional
    public void revokeSession(UUID sessionId) {
        sessions.findById(sessionId).ifPresent(session -> revokeSession(session, clock.instant()));
    }

    @Transactional
    public void revokeAllSessions(UUID accountId) {
        Instant now = clock.instant();
        sessions.findByAccountIdAndRevokedAtIsNullOrderByLastUsedAtDesc(accountId)
                .forEach(session -> refreshTokens.markAllUsedForSession(session.getId(), now));
        sessions.revokeAll(accountId, now);
    }

    @Transactional
    public void revokeOtherSessions(UUID accountId, UUID keptSessionId) {
        Instant now = clock.instant();
        sessions.findByAccountIdAndRevokedAtIsNullOrderByLastUsedAtDesc(accountId).stream()
                .filter(session -> !session.getId().equals(keptSessionId))
                .forEach(session -> refreshTokens.markAllUsedForSession(session.getId(), now));
        sessions.revokeAllExcept(accountId, keptSessionId, now);
    }

    /** The session that a presented refresh token belongs to, without spending the token. */
    @Transactional(readOnly = true)
    public Optional<UUID> sessionOf(String presentedToken) {
        return refreshTokens.findByTokenHash(SecretTokens.hash(presentedToken))
                .map(RefreshToken::getSessionId);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> accountIdOfSession(UUID sessionId) {
        return sessions.findById(sessionId).map(AuthSession::getAccountId);
    }

    private void revokeSession(AuthSession session, Instant now) {
        refreshTokens.markAllUsedForSession(session.getId(), now);
        session.revoke(now);
        sessions.save(session);
    }

    private IssuedTokenPair issuePair(
            AuthSession session,
            UUID accountId,
            String email,
            boolean emailVerified,
            Set<ApplicationRole> roles,
            Instant now) {
        String rawRefreshToken = SecretTokens.generate();
        refreshTokens.save(RefreshToken.issue(
                UUID.randomUUID(),
                session.getId(),
                SecretTokens.hash(rawRefreshToken),
                now,
                now.plus(properties.refreshTokenTtl())));
        String accessToken = jwtIssuer.issueAccessToken(accountId, email, emailVerified, roles);
        return new IssuedTokenPair(
                accessToken,
                properties.accessTokenTtl(),
                rawRefreshToken,
                properties.refreshTokenTtl(),
                session.getId());
    }

    /** The account facts a rotation needs, so this service never reaches into the account store. */
    public record AccountView(
            UUID accountId,
            String email,
            boolean emailVerified,
            Set<ApplicationRole> roles,
            boolean canAuthenticate,
            @Nullable String blockedReason
    ) {
    }
}
