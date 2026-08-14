package com.fitness.auth.internal.security;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;

@Component
final class SecurityCurrentUserProvider implements CurrentUserProvider {

    @Override
    public Optional<CurrentUser> currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof FitnessJwtAuthenticationToken token && authentication.isAuthenticated()) {
            return Optional.of(token.currentUser());
        }
        return Optional.empty();
    }
}
