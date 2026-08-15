package com.fitness.exercise.internal.service;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;

final class ExerciseAccessRules {

    private ExerciseAccessRules() {
    }

    static CurrentUser requireVerified(CurrentUser user) {
        if (!user.emailVerified()) {
            throw new ForbiddenException(ErrorCode.EMAIL_NOT_VERIFIED,
                    "A verified email address is required");
        }
        return user;
    }

    static CurrentUser requireAdministrator(CurrentUser user) {
        requireVerified(user);
        if (!user.hasRole(ApplicationRole.ADMIN)) {
            throw new ForbiddenException(ErrorCode.ACCESS_DENIED,
                    "Administrator role is required");
        }
        return user;
    }
}
