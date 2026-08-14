package com.fitness.shared.error;

import org.springframework.http.HttpStatus;

public final class BadRequestException extends ApiException {

    public BadRequestException(ErrorCode code, String detail) {
        super(HttpStatus.BAD_REQUEST, code, detail);
    }
}
