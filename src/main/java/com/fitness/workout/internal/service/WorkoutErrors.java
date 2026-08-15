package com.fitness.workout.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.util.function.Supplier;

/** Turns domain refusals into transport errors, matching the typed reasons exhaustively. */
final class WorkoutErrors {

    private WorkoutErrors() {
    }

    static void run(Runnable operation) {
        get(() -> {
            operation.run();
            return null;
        });
    }

    static <T> T get(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, message(exception));
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.WORKOUT_NOT_EDITABLE, message(exception));
        }
    }

    /**
     * An unknown session and somebody else's session look identical from the outside, so that an
     * identifier cannot be probed for existence.
     */
    static NotFoundException sessionNotFound() {
        return new NotFoundException(ErrorCode.WORKOUT_NOT_FOUND, "The session was not found");
    }

    static NotFoundException setNotFound() {
        return new NotFoundException(ErrorCode.WORKOUT_SET_NOT_FOUND, "The set was not found");
    }

    static RuntimeException of(IngestionOutcome.Rejected rejected) {
        return switch (rejected.reason()) {
            case NOT_YOURS -> sessionNotFound();
            case START_IN_FUTURE -> new BadRequestException(
                    ErrorCode.WORKOUT_START_IN_FUTURE, rejected.detail());
            case START_TOO_OLD -> new BadRequestException(
                    ErrorCode.WORKOUT_START_TOO_OLD, rejected.detail());
            case ANOTHER_SESSION_IN_PROGRESS -> new ConflictException(
                    ErrorCode.WORKOUT_ALREADY_IN_PROGRESS, rejected.detail());
            case PLAN_DAY_UNAVAILABLE -> new NotFoundException(
                    ErrorCode.WORKOUT_PLAN_DAY_NOT_FOUND, rejected.detail());
        };
    }

    private static String message(RuntimeException exception) {
        String detail = exception.getMessage();
        return detail == null || detail.isBlank() ? "The request was rejected" : detail;
    }
}
