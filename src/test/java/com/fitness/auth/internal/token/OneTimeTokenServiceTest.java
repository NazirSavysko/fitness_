package com.fitness.auth.internal.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.auth.internal.domain.OneTimeToken;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.OneTimeTokenRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verification and reset links. The repository is stubbed with the same state semantics the SQL
 * has — in particular that marking a token used is conditional — because the properties under test
 * are exactly those: spent once, expired, superseded.
 */
class OneTimeTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    private final OneTimeTokenRepository repository = mock(OneTimeTokenRepository.class);
    private final List<OneTimeToken> stored = new ArrayList<>();
    private final Set<UUID> used = new HashSet<>();

    @BeforeEach
    void setUp() {
        when(repository.save(any(OneTimeToken.class))).thenAnswer(invocation -> {
            OneTimeToken token = invocation.getArgument(0);
            stored.add(token);
            return token;
        });
        when(repository.findByTokenHashAndPurpose(any(), any())).thenAnswer(invocation -> {
            byte[] hash = invocation.getArgument(0);
            OneTimeTokenPurpose purpose = invocation.getArgument(1);
            return stored.stream()
                    .filter(token -> token.getPurpose() == purpose)
                    .filter(token -> Arrays.equals(token.getTokenHash(), hash))
                    .filter(token -> !used.contains(token.getId()))
                    .findFirst();
        });
        when(repository.markUsed(any(UUID.class), any(Instant.class))).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(0);
            return used.add(id) ? 1 : 0;
        });
        when(repository.invalidateOutstanding(any(UUID.class), any(), any(Instant.class)))
                .thenAnswer(invocation -> {
                    UUID accountId = invocation.getArgument(0);
                    OneTimeTokenPurpose purpose = invocation.getArgument(1);
                    long invalidated = stored.stream()
                            .filter(token -> token.getAccountId().equals(accountId))
                            .filter(token -> token.getPurpose() == purpose)
                            .filter(token -> used.add(token.getId()))
                            .count();
                    return (int) invalidated;
                });
        when(repository.countByAccountIdAndPurposeAndCreatedAtAfter(any(UUID.class), any(), any(Instant.class)))
                .thenAnswer(invocation -> {
                    UUID accountId = invocation.getArgument(0);
                    OneTimeTokenPurpose purpose = invocation.getArgument(1);
                    Instant after = invocation.getArgument(2);
                    return (int) stored.stream()
                            .filter(token -> token.getAccountId().equals(accountId))
                            .filter(token -> token.getPurpose() == purpose)
                            .filter(token -> token.getCreatedAt().isAfter(after))
                            .count();
                });
    }

    @Test
    void aLinkCannotBeUsedTwice() {
        OneTimeTokenService service = service(NOW);
        String token = service.issue(ACCOUNT_ID, OneTimeTokenPurpose.EMAIL_VERIFICATION).orElseThrow();

        assertThat(service.redeem(token, OneTimeTokenPurpose.EMAIL_VERIFICATION)).contains(ACCOUNT_ID);
        assertThat(service.redeem(token, OneTimeTokenPurpose.EMAIL_VERIFICATION)).isEmpty();
    }

    @Test
    void anExpiredLinkIsRejected() {
        String token = service(NOW).issue(ACCOUNT_ID, OneTimeTokenPurpose.PASSWORD_RESET).orElseThrow();

        assertThat(service(NOW.plus(Duration.ofHours(2)))
                .redeem(token, OneTimeTokenPurpose.PASSWORD_RESET)).isEmpty();
    }

    @Test
    void requestingANewLinkInvalidatesThePreviousOne() {
        OneTimeTokenService service = service(NOW);
        String first = service.issue(ACCOUNT_ID, OneTimeTokenPurpose.EMAIL_VERIFICATION).orElseThrow();
        String second = service.issue(ACCOUNT_ID, OneTimeTokenPurpose.EMAIL_VERIFICATION).orElseThrow();

        assertThat(service.redeem(first, OneTimeTokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        assertThat(service.redeem(second, OneTimeTokenPurpose.EMAIL_VERIFICATION)).contains(ACCOUNT_ID);
    }

    @Test
    void aLinkIssuedForOnePurposeCannotBeRedeemedForAnother() {
        OneTimeTokenService service = service(NOW);
        String token = service.issue(ACCOUNT_ID, OneTimeTokenPurpose.EMAIL_VERIFICATION).orElseThrow();

        assertThat(service.redeem(token, OneTimeTokenPurpose.PASSWORD_RESET)).isEmpty();
    }

    @Test
    void theFourthLinkWithinAnHourIsRefused() {
        OneTimeTokenService service = service(NOW);

        assertThat(service.issue(ACCOUNT_ID, OneTimeTokenPurpose.PASSWORD_RESET)).isPresent();
        assertThat(service.issue(ACCOUNT_ID, OneTimeTokenPurpose.PASSWORD_RESET)).isPresent();
        assertThat(service.issue(ACCOUNT_ID, OneTimeTokenPurpose.PASSWORD_RESET)).isPresent();
        assertThat(service.issue(ACCOUNT_ID, OneTimeTokenPurpose.PASSWORD_RESET)).isEmpty();
    }

    @Test
    void onlyTheHashIsStored() {
        String token = service(NOW).issue(ACCOUNT_ID, OneTimeTokenPurpose.EMAIL_VERIFICATION).orElseThrow();

        assertThat(stored).singleElement().satisfies(saved -> {
            assertThat(saved.getTokenHash()).hasSize(32);
            assertThat(new String(saved.getTokenHash(), StandardCharsets.UTF_8)).isNotEqualTo(token);
            assertThat(saved.getTokenHash()).isEqualTo(SecretTokens.hash(token));
        });
    }

    @Test
    void generatedTokensAreDistinctAndCarryFullEntropy() {
        Set<String> tokens = new HashSet<>();
        for (int index = 0; index < 200; index++) {
            tokens.add(SecretTokens.generate());
        }

        assertThat(tokens).hasSize(200);
        assertThat(java.util.Base64.getUrlDecoder().decode(tokens.iterator().next()))
                .hasSize(SecretTokens.BYTES);
    }

    private OneTimeTokenService service(Instant now) {
        return new OneTimeTokenService(repository, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void redeemingAnUnknownTokenReportsNothing() {
        when(repository.findByTokenHashAndPurpose(any(), eq(OneTimeTokenPurpose.PASSWORD_RESET)))
                .thenReturn(Optional.empty());

        assertThat(service(NOW).redeem(SecretTokens.generate(), OneTimeTokenPurpose.PASSWORD_RESET))
                .isEmpty();
    }
}
