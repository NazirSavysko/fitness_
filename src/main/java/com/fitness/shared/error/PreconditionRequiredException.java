package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class PreconditionRequiredException extends ApiException {

    public PreconditionRequiredException(ErrorCode code, String detail) {
        super(HttpStatus.PRECONDITION_REQUIRED, code, detail);
    }
}
