package com.fitness.auth.internal.security;

import java.io.Serial;
import java.util.Collection;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.fitness.auth.api.CurrentUser;

final class FitnessJwtAuthenticationToken extends JwtAuthenticationToken {

    @Serial
    private static final long serialVersionUID = 1L;
    private final CurrentUser currentUser;

    FitnessJwtAuthenticationToken(
            Jwt jwt,
            Collection<? extends GrantedAuthority> authorities,
            CurrentUser currentUser) {
        super(jwt, authorities, currentUser.userId().toString());
        this.currentUser = currentUser;
    }

    CurrentUser currentUser() {
        return currentUser;
    }
}
