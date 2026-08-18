package com.fitness.media.api;

import java.time.Instant;

/**
 * A pre-signed GET link and the moment it stops working (docs/11 §11.4: fifteen minutes).
 *
 * <p>{@code expiresAt} travels with the link because the client needs it: a player holding a URL for
 * an hour and failing silently is worse than one that knows to ask again.
 */
public record MediaViewLink(String url, Instant expiresAt) {
}
