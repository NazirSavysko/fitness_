package com.fitness.media.api;

import java.time.Instant;
import java.util.UUID;

/**
 * A short-lived direct-to-storage PUT link. The application server never carries the bytes
 * (docs/11 §11.4) — a hundred megabytes through a Spring controller is memory nobody has and latency
 * nobody needs.
 *
 * <p>The declared size, content type and duration are part of what was signed. A client that uploads
 * something else gets a signature failure from storage rather than a surprise in the database.
 */
public record MediaUploadTicket(UUID mediaFileId, String uploadUrl, Instant expiresAt) {
}
