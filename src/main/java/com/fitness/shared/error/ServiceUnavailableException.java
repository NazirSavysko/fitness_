package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Something the application depends on is not answering. Nothing was decided and nothing was
 * changed — the caller may try the same request again.
 *
 * <p>Distinct from an internal error on purpose: a 500 tells the client that retrying is pointless
 * and tells us that something is broken in the code, and neither is true when an object store is
 * merely unreachable.
 */
public final class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(ErrorCode code, String detail) {
        super(HttpStatus.SERVICE_UNAVAILABLE, code, detail);
    }
}
