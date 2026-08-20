package com.fitness.notification.internal.service;

import java.util.Objects;
import java.util.UUID;

/**
 * Everything needed to address one person: who they are, where the email goes, and which language
 * to write it in.
 *
 * <p>Assembled from {@code auth} (the address and the state of the account) and {@code user} (the
 * language and the name). Those two lookups are the whole of this module's curiosity about anybody
 * — docs/12 §12.4 forbids the rest.
 */
public record Recipient(UUID userId, String email, String displayName, String language) {

    public Recipient {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(language, "language");
    }
}
