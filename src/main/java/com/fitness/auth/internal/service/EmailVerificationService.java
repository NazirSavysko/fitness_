package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.AccountEmailVerified;
import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.token.OneTimeTokenService;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final AccountRepository accounts;
    private final OneTimeTokenService oneTimeTokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public void verify(String rawToken) {
        UUID accountId = oneTimeTokens.redeem(rawToken, OneTimeTokenPurpose.EMAIL_VERIFICATION)
                .orElseThrow(AuthErrors::invalidLink);
        Account account = accounts.findById(accountId).orElseThrow(AuthErrors::invalidLink);
        account.verifyEmail(clock.instant());
        accounts.save(account);
        events.publishEvent(new AccountEmailVerified(UUID.randomUUID(), accountId, clock.instant()));
        log.info("Verified the email address of account {}", accountId);
    }

    /**
     * Always reports success. Whether the address exists, is already verified or has spent its
     * hourly allowance is not the caller's business.
     */
    @Transactional
    public void resend(String rawEmail) {
        Optional<Account> account = accounts.findByEmail(Account.normalizeEmail(rawEmail));
        if (account.isEmpty() || account.get().isEmailVerified()) {
            return;
        }
        oneTimeTokens.issue(account.get().getId(), OneTimeTokenPurpose.EMAIL_VERIFICATION)
                .ifPresent(token -> events.publishEvent(new AccountRegistered(
                        UUID.randomUUID(),
                        account.get().getId(),
                        account.get().getEmail(),
                        token,
                        clock.instant())));
    }
}
