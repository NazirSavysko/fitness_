package com.fitness.shared.web;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.PreconditionRequiredException;
import org.jspecify.annotations.Nullable;

/**
 * Optimistic concurrency over HTTP, in one place.
 *
 * <p>docs/03 §3.7 states the policy: an endpoint that replaces a resource the client read first
 * requires {@code If-Match} carrying the version it read. Two devices editing the same form is not
 * a rare case, and without this the second write silently erases the first.
 *
 * <p>The three answers a client can get are machine-readable codes, never text (docs/24 §24.2):
 *
 * <ul>
 *   <li>{@code PRECONDITION_REQUIRED} (428) — the header was missing. Read the resource, retry.
 *   <li>{@code INVALID_ETAG} (400) — the header was malformed. A client bug, not a race.
 *   <li>{@code STALE_RESOURCE_VERSION} (412) — somebody else wrote first. Re-read, merge, retry.
 * </ul>
 *
 * <p>This lived as two byte-identical copies, {@code EtagSupport} in {@code user} and
 * {@code ExerciseEtagSupport} in {@code exercise}. A third module would have made a third, and the
 * first one to drift would have done so silently.
 *
 * <p>Only strong, quoted, numeric tags are accepted. {@code W/} is refused because a weak tag makes
 * no promise about the exact version, and {@code *} because "whatever is there now" is the opposite
 * of what this is for.
 */
public final class ETags {

    private ETags() {
    }

    public static String fromVersion(long version) {
        return "\"" + version + "\"";
    }

    public static long requireVersion(@Nullable String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new PreconditionRequiredException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "The If-Match header is required for this operation."
            );
        }

        String value = ifMatch.trim();
        if (value.startsWith("W/") || value.equals("*") || value.indexOf(',') >= 0
                || value.length() < 3 || value.charAt(0) != '"'
                || value.charAt(value.length() - 1) != '"') {
            throw invalidEtag();
        }

        String version = value.substring(1, value.length() - 1);
        if (version.isEmpty() || !version.chars().allMatch(Character::isDigit)) {
            throw invalidEtag();
        }

        try {
            return Long.parseLong(version);
        } catch (NumberFormatException exception) {
            throw invalidEtag();
        }
    }

    private static BadRequestException invalidEtag() {
        return new BadRequestException(
                ErrorCode.INVALID_ETAG,
                "If-Match must contain one strong, quoted numeric entity tag."
        );
    }
}
