package com.fitness.auth.internal.security;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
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

/**
 * Turns a verified access token into authorities. Roles arrive as the flat {@code roles} claim
 * (see {@code docs/27-auth.md} §27.3), and a verified email becomes its own authority so that
 * "requires a confirmed address" is expressed once, not as scattered conditionals.
 */
@Component
final class AccessTokenAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {

    static final String EMAIL_VERIFIED_AUTHORITY = "EMAIL_VERIFIED";

    private static final OAuth2Error INVALID_SUBJECT = new OAuth2Error(
            "invalid_token", "The token subject must be a UUID.", null);

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        UUID accountId = parseSubject(jwt.getSubject());
        Set<ApplicationRole> roles = extractRoles(jwt);
        boolean emailVerified = Boolean.TRUE.equals(jwt.getClaim("email_verified"));

        Collection<GrantedAuthority> authorities = new ArrayList<>(roles.size() + 1);
        roles.stream()
                .map(ApplicationRole::authority)
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
        if (emailVerified) {
            authorities.add(new SimpleGrantedAuthority(EMAIL_VERIFIED_AUTHORITY));
        }

        CurrentUser currentUser = new CurrentUser(
                accountId, optionalString(jwt.getClaim("email")), emailVerified, roles);
        return new FitnessJwtAuthenticationToken(jwt, authorities, currentUser);
    }

    private static UUID parseSubject(@Nullable String subject) {
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new OAuth2AuthenticationException(
                    INVALID_SUBJECT, INVALID_SUBJECT.getDescription(), exception);
        }
    }

    private static Set<ApplicationRole> extractRoles(Jwt jwt) {
        List<String> claim = jwt.getClaimAsStringList("roles");
        if (claim == null || claim.isEmpty()) {
            return Set.of();
        }
        EnumSet<ApplicationRole> roles = EnumSet.noneOf(ApplicationRole.class);
        for (String name : claim) {
            try {
                roles.add(ApplicationRole.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // An unknown role name grants nothing; tokens are ours, but the check stays.
            }
        }
        return roles;
    }

    private static @Nullable String optionalString(@Nullable Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }
}
