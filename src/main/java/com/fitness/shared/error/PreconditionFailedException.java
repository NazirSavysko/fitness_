package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class PreconditionFailedException extends ApiException {

    public PreconditionFailedException(ErrorCode code, String detail) {
        super(HttpStatus.PRECONDITION_FAILED, code, detail);
    }
}
