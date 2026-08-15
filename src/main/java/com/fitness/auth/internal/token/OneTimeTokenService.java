package com.fitness.auth.internal.token;

import com.fitness.auth.internal.domain.OneTimeToken;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.OneTimeTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single-use links for email verification and password reset.
 *
 * <p>Issuing a new link of the same kind spends the previous one, and redeeming is a conditional
 * update, so a link cannot be used twice even if two requests arrive together. The raw value is
 * returned once and never stored or logged.
 */
@Service
@RequiredArgsConstructor
public class OneTimeTokenService {

    public static final Duration EMAIL_VERIFICATION_TTL = Duration.ofHours(24);
    public static final Duration PASSWORD_RESET_TTL = Duration.ofHours(1);
    private static final int MAX_ISSUES_PER_HOUR = 3;

    private final OneTimeTokenRepository tokens;
    private final Clock clock;

    /** @return the raw token, or empty when the hourly limit for this address is exhausted */
    @Transactional
    public Optional<String> issue(UUID accountId, OneTimeTokenPurpose purpose) {
        Instant now = clock.instant();
        if (tokens.countByAccountIdAndPurposeAndCreatedAtAfter(
                accountId, purpose, now.minus(Duration.ofHours(1))) >= MAX_ISSUES_PER_HOUR) {
            return Optional.empty();
        }
        tokens.invalidateOutstanding(accountId, purpose, now);
        String rawToken = SecretTokens.generate();
        tokens.save(OneTimeToken.issue(
                UUID.randomUUID(),
                accountId,
                purpose,
                SecretTokens.hash(rawToken),
                now,
                now.plus(ttl(purpose))));
        return Optional.of(rawToken);
    }

    /** @return the account the link belongs to, or empty when it is unknown, spent or expired */
    @Transactional
    public Optional<UUID> redeem(String rawToken, OneTimeTokenPurpose purpose) {
        Instant now = clock.instant();
        Optional<OneTimeToken> found =
                tokens.findByTokenHashAndPurpose(SecretTokens.hash(rawToken), purpose);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OneTimeToken token = found.get();
        if (!token.isUsable(now) || tokens.markUsed(token.getId(), now) == 0) {
            return Optional.empty();
        }
        return Optional.of(token.getAccountId());
    }

    private static Duration ttl(OneTimeTokenPurpose purpose) {
        return switch (purpose) {
            case EMAIL_VERIFICATION -> EMAIL_VERIFICATION_TTL;
            case PASSWORD_RESET -> PASSWORD_RESET_TTL;
        };
    }
}
