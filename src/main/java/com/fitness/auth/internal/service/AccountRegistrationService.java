package com.fitness.auth.internal.service;

import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.internal.domain.Account;
import com.fitness.auth.internal.domain.OneTimeTokenPurpose;
import com.fitness.auth.internal.repository.AccountRepository;
import com.fitness.auth.internal.security.AuthProperties;
import com.fitness.auth.internal.token.OneTimeTokenService;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration. The request carries an address and a password and nothing else — there is no role
 * parameter to ignore, because a field that does not exist cannot be smuggled past validation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountRegistrationService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final OneTimeTokenService oneTimeTokens;
    private final ApplicationEventPublisher events;
    private final AuthProperties properties;
    private final Clock clock;

    @Transactional
    public RegisteredAccount register(String rawEmail, String rawPassword) {
        String email = Account.normalizeEmail(rawEmail);
        if (accounts.existsByEmail(email)) {
            throw AuthErrors.emailAlreadyRegistered();
        }
        Account account = Account.register(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(rawPassword),
                properties.devAutoVerifyEmail(),
                clock.instant());
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException exception) {
            throw AuthErrors.emailAlreadyRegistered();
        }

        String verificationToken = account.isEmailVerified()
                ? ""
                : oneTimeTokens.issue(account.getId(), OneTimeTokenPurpose.EMAIL_VERIFICATION).orElse("");
        events.publishEvent(new AccountRegistered(
                UUID.randomUUID(), account.getId(), account.getEmail(), verificationToken, clock.instant()));
        log.info("Registered account {}", account.getId());
        return new RegisteredAccount(account.getId(), account.getEmail(), account.isEmailVerified());
    }

    public record RegisteredAccount(UUID id, String email, boolean emailVerified) {
    }
}
