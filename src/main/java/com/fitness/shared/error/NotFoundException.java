package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class NotFoundException extends ApiException {

    public NotFoundException(ErrorCode code, String detail) {
        super(HttpStatus.NOT_FOUND, code, detail);
    }
}
