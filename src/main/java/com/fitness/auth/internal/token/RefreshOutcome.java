package com.fitness.auth.internal.token;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Every way a refresh attempt can end. A sealed hierarchy so the caller must handle each case:
 * a forgotten branch here would be a token that silently keeps working.
 */
public sealed interface RefreshOutcome {

    record Rotated(IssuedTokenPair tokens) implements RefreshOutcome {
    }

    /** The presented token was already spent, so the whole session is gone. */
    record Reused(UUID sessionId) implements RefreshOutcome {
    }

    record Expired() implements RefreshOutcome {
    }

    record Unknown() implements RefreshOutcome {
    }

    record SessionRevoked() implements RefreshOutcome {
    }

    record AccountNotAllowed(@Nullable String reason) implements RefreshOutcome {
    }
}
