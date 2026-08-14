package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class ConflictException extends ApiException {

    public ConflictException(ErrorCode code, String detail) {
        super(HttpStatus.CONFLICT, code, detail);
    }
}
