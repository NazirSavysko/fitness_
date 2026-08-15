package com.fitness.exercise.web;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.PreconditionRequiredException;
import org.jspecify.annotations.Nullable;

final class ExerciseEtagSupport {

    private ExerciseEtagSupport() {
    }

    static String fromVersion(long version) {
        return "\"" + version + "\"";
    }

    static long requireVersion(@Nullable String ifMatch) {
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
