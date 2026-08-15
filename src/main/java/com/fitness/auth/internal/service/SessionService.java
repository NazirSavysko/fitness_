package com.fitness.auth.internal.service;

import com.fitness.auth.internal.domain.AuthSession;
import com.fitness.auth.internal.repository.AuthSessionRepository;
import com.fitness.auth.internal.token.RefreshTokenService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionService {

    private final AuthSessionRepository sessions;
    private final RefreshTokenService refreshTokens;

    @Transactional(readOnly = true)
    public List<SessionView> list(UUID accountId, @Nullable UUID currentSessionId) {
        return sessions.findByAccountIdAndRevokedAtIsNullOrderByLastUsedAtDesc(accountId).stream()
                .map(session -> toView(session, currentSessionId))
                .toList();
    }

    @Transactional
    public void terminate(UUID accountId, UUID sessionId) {
        AuthSession session = sessions.findByIdAndAccountId(sessionId, accountId)
                .orElseThrow(AuthErrors::sessionNotFound);
        if (!session.isActive()) {
            throw AuthErrors.sessionNotFound();
        }
        refreshTokens.revokeSession(session.getId());
    }

    private static SessionView toView(AuthSession session, @Nullable UUID currentSessionId) {
        return new SessionView(
                session.getId(),
                session.getCreatedAt(),
                session.getLastUsedAt(),
                session.getIpAddress(),
                session.getUserAgent(),
                session.getId().equals(currentSessionId));
    }

    public record SessionView(
            UUID id,
            Instant createdAt,
            Instant lastUsedAt,
            @Nullable String ipAddress,
            @Nullable String userAgent,
            boolean current
    ) {
    }
}
