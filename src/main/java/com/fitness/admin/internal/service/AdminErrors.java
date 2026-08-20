package com.fitness.admin.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;

/** The refusals this module makes, in one place so their wording stays consistent. */
final class AdminErrors {

    private AdminErrors() {
    }

    static NotFoundException accountNotFound() {
        return new NotFoundException(ErrorCode.ADMIN_ACCOUNT_NOT_FOUND, "Account was not found");
    }

    /** docs/13 §13.4: the reason is mandatory, and a whitespace-only one is not a reason. */
    static BadRequestException reasonRequired() {
        return new BadRequestException(
                ErrorCode.ADMIN_REASON_REQUIRED,
                "A reason is required. It is recorded in the log and shown to the blocked person.");
    }

    /**
     * An administrator locking themselves out is not a mistake worth allowing. It also happens to
     * be the fastest way to end up with an installation nobody can administer.
     */
    static ForbiddenException notOnYourself(String action) {
        return new ForbiddenException(
                ErrorCode.ADMIN_SELF_ACTION_NOT_ALLOWED,
                "An administrator cannot " + action + " their own account");
    }
}
