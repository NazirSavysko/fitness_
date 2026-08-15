package com.fitness.workout.web;

import com.fitness.auth.api.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The only check the transport layer performs. Who may read or write which session is decided in
 * the service layer, where the data is owned (docs/02 §2.4).
 */
@Component("workoutWebAccess")
@RequiredArgsConstructor
public class WorkoutWebAccess {

    private final CurrentUserProvider currentUserProvider;

    public boolean emailVerified() {
        return currentUserProvider.requireCurrentUser().emailVerified();
    }
}
