package com.fitness.auth.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Length, plus a rejection list of passwords everyone already tried.
 *
 * <p>Twelve characters and no composition rules, per {@code docs/27-auth.md} §27.5: length buys more
 * than a mandatory capital letter, and rules that annoy people move passwords onto sticky notes.
 * The value is never logged, not even in a validation message.
 */
public final class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    static final int MINIMUM_LENGTH = 12;
    static final int MAXIMUM_LENGTH = 200;
    private static final Set<String> COMMON_PASSWORDS = loadCommonPasswords();

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (value.length() < MINIMUM_LENGTH || value.length() > MAXIMUM_LENGTH) {
            return false;
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            return false;
        }
        return !COMMON_PASSWORDS.contains(value.toLowerCase(Locale.ROOT));
    }

    private static Set<String> loadCommonPasswords() {
        Set<String> passwords = new HashSet<>();
        try (InputStream stream = StrongPasswordValidator.class
                .getResourceAsStream("/auth/common-passwords.txt")) {
            if (stream == null) {
                throw new IllegalStateException("The common-password list is missing from the classpath");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String candidate = line.strip().toLowerCase(Locale.ROOT);
                    if (!candidate.isEmpty() && !candidate.startsWith("#")) {
                        passwords.add(candidate);
                    }
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("The common-password list could not be read", exception);
        }
        return Set.copyOf(passwords);
    }
}
