package com.fitness.auth.api;

import java.util.Optional;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

public interface CurrentUserProvider {

    Optional<CurrentUser> currentUser();

    default CurrentUser requireCurrentUser() {
        return currentUser().orElseThrow(() ->
                new AuthenticationCredentialsNotFoundException("An authenticated user is required"));
    }
}
