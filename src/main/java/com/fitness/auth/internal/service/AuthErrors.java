package com.fitness.auth.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * The vocabulary of authentication failures.
 *
 * <p>{@link #invalidCredentials()} is deliberately the only answer to both "no such address" and
 * "wrong password". Any distinction between them turns the login form into a directory of
 * registered addresses.
 */
public final class AuthErrors {

    public static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email address or password";

    private AuthErrors() {
    }

    public static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
    }

    public static BadCredentialsException tooManyAttempts() {
        return new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
    }

    public static ForbiddenException blocked(String reason) {
        return new ForbiddenException(ErrorCode.ACCOUNT_BLOCKED, "This account is blocked: " + reason);
    }

    public static ForbiddenException notAllowed() {
        return new ForbiddenException(ErrorCode.ACCOUNT_NOT_ACTIVE, "This account may not sign in");
    }

    public static ConflictException emailAlreadyRegistered() {
        return new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, "This email address is already registered");
    }

    public static BadRequestException invalidLink() {
        return new BadRequestException(
                ErrorCode.INVALID_OR_EXPIRED_LINK, "This link is invalid, already used or expired");
    }

    public static BadRequestException missingRefreshToken() {
        return new BadRequestException(ErrorCode.REFRESH_TOKEN_REQUIRED, "A refresh token is required");
    }

    public static NotFoundException sessionNotFound() {
        return new NotFoundException(ErrorCode.SESSION_NOT_FOUND, "Session was not found");
    }

    public static NotFoundException accountNotFound() {
        return new NotFoundException(ErrorCode.ACCOUNT_NOT_FOUND, "Account was not found");
    }

    public static ConflictException deletionNotAllowed(String reason) {
        return new ConflictException(ErrorCode.ACCOUNT_DELETION_NOT_ALLOWED, reason);
    }
}
