package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A limit measured over time rather than over content: the caller is not wrong, only too fast.
 *
 * <p>Carries a machine-readable code like every other failure (docs/22 §22.1 point 4), so a client
 * can back off on its own rather than parsing a sentence that might be in any language.
 */
public final class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(ErrorCode code, String detail) {
        super(HttpStatus.TOO_MANY_REQUESTS, code, detail);
    }
}
