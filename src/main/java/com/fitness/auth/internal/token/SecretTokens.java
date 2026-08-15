package com.fitness.auth.internal.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Opaque secrets: 32 random bytes, base64url encoded, stored only as a SHA-256 hash.
 *
 * <p>SHA-256 is right here and wrong for passwords: these values already carry 256 bits of entropy,
 * so there is nothing to brute force. Passwords go through {@code PasswordEncoder} instead.
 */
public final class SecretTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    public static final int BYTES = 32;

    private SecretTokens() {
    }

    public static String generate() {
        byte[] value = new byte[BYTES];
        RANDOM.nextBytes(value);
        return ENCODER.encodeToString(value);
    }

    public static byte[] hash(String rawToken) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", exception);
        }
    }
}
