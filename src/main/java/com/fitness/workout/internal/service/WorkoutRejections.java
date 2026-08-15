package com.fitness.workout.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ErrorCode.*;
import com.fitness.shared.error.NotFoundException;

/**
 * Turns a typed refusal into the error the client sees. Matched exhaustively, so a new reason
 * cannot be added without deciding what it looks like on the wire.
 */
public final class WorkoutRejections {

    private WorkoutRejections() {
    }

    public static RuntimeException toException(IngestionOutcome.Rejected rejected) {
        return switch (rejected.reason()) {
            case NOT_YOURS -> new NotFoundException(
                    ErrorCode.WORKOUT_NOT_FOUND, "The session was not found");
            case START_IN_FUTURE -> new BadRequestException(
                    ErrorCode.WORKOUT_START_IN_FUTURE, rejected.detail());
            case START_TOO_OLD -> new BadRequestException(
                    ErrorCode.WORKOUT_START_TOO_OLD, rejected.detail());
            // The refusal carries the session already running, so the client can offer to resume it.
            case ANOTHER_SESSION_IN_PROGRESS -> new ConflictException(
                    ErrorCode.WORKOUT_ALREADY_IN_PROGRESS,
                    rejected.detail() + ": " + rejected.conflictingSessionId());
            case PLAN_DAY_UNAVAILABLE -> new NotFoundException(
                    ErrorCode.WORKOUT_PLAN_DAY_NOT_FOUND, rejected.detail());
        };
    }
}
