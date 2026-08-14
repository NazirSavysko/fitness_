package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class ForbiddenException extends ApiException {

    public ForbiddenException(ErrorCode code, String detail) {
        super(HttpStatus.FORBIDDEN, code, detail);
    }
}
