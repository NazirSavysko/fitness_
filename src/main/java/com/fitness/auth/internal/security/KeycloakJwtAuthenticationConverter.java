package com.fitness.auth.internal.security;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;

@Component
final class KeycloakJwtAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {

    private static final OAuth2Error INVALID_SUBJECT = new OAuth2Error(
            "invalid_token",
            "The token subject must be a UUID.",
            null);

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        UUID userId = parseSubject(jwt.getSubject());
        Set<ApplicationRole> roles = extractRoles(jwt);
        Collection<GrantedAuthority> authorities = roles.stream()
                .map(ApplicationRole::authority)
                .map(SimpleGrantedAuthority::new)
                .map(GrantedAuthority.class::cast)
                .toList();
        CurrentUser currentUser = new CurrentUser(
                userId,
                optionalString(jwt.getClaim("email")),
                Boolean.TRUE.equals(jwt.getClaim("email_verified")),
                roles);
        return new FitnessJwtAuthenticationToken(jwt, authorities, currentUser);
    }

    private static UUID parseSubject(@Nullable String subject) {
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new OAuth2AuthenticationException(INVALID_SUBJECT, INVALID_SUBJECT.getDescription(), exception);
        }
    }

    private static Set<ApplicationRole> extractRoles(Jwt jwt) {
        Object realmAccess = jwt.getClaims().get("realm_access");
        if (!(realmAccess instanceof Map<?, ?> realmAccessMap)) {
            return Set.of();
        }
        Object rolesClaim = realmAccessMap.get("roles");
        if (!(rolesClaim instanceof Collection<?> values)) {
            return Set.of();
        }
        EnumSet<ApplicationRole> roles = EnumSet.noneOf(ApplicationRole.class);
        for (Object value : values) {
            if (value instanceof String roleName) {
                try {
                    roles.add(ApplicationRole.valueOf(roleName));
                } catch (IllegalArgumentException ignored) {
                    // Keycloak built-in and client roles are intentionally ignored.
                }
            }
        }
        return roles;
    }

    private static @Nullable String optionalString(@Nullable Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }
}
