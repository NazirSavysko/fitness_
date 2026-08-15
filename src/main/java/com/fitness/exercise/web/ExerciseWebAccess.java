package com.fitness.exercise.web;

import com.fitness.auth.api.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("exerciseWebAccess")
@RequiredArgsConstructor
public class ExerciseWebAccess {

    private final CurrentUserProvider currentUserProvider;

    public boolean emailVerified() {
        return currentUserProvider.requireCurrentUser().emailVerified();
    }
}
