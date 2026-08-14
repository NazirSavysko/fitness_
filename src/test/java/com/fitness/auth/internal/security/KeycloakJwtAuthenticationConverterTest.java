package com.fitness.auth.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;

class KeycloakJwtAuthenticationConverterTest {

    private static final UUID USER_ID = UUID.fromString("15b9aa95-d2fc-4a0f-a072-608bff22de10");
    private final KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void convert_realmRolesAndClaims_mapsWhitelistedCurrentUser() {
        Jwt jwt = jwt(
                USER_ID.toString(),
                Map.of("roles", List.of("USER", "TRAINER", "offline_access", "unknown-role")),
                Map.of("fitness-web", Map.of("roles", List.of("ADMIN"))));

        JwtAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_TRAINER");
        assertThat(authentication.getName()).isEqualTo(USER_ID.toString());
        assertThat(authentication).isInstanceOf(FitnessJwtAuthenticationToken.class);

        CurrentUser currentUser = ((FitnessJwtAuthenticationToken) authentication).currentUser();
        assertThat(currentUser.userId()).isEqualTo(USER_ID);
        assertThat(currentUser.email()).isEqualTo("athlete@example.test");
        assertThat(currentUser.emailVerified()).isTrue();
        assertThat(currentUser.roles()).containsExactlyInAnyOrder(ApplicationRole.USER, ApplicationRole.TRAINER);
    }

    @Test
    void convert_clientAndUnknownRoles_doesNotGrantApplicationAuthorities() {
        Jwt jwt = jwt(
                USER_ID.toString(),
                Map.of("roles", List.of("offline_access", "default-roles-fitness", "user")),
                Map.of("fitness-web", Map.of("roles", List.of("USER", "ADMIN"))));

        JwtAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities()).isEmpty();
        assertThat(((FitnessJwtAuthenticationToken) authentication).currentUser().roles()).isEmpty();
    }

    @Test
    void convert_nonUuidSubject_rejectsToken() {
        Jwt jwt = jwt("not-a-uuid", Map.of("roles", List.of("USER")), Map.of());

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(error -> assertThat(((OAuth2AuthenticationException) error).getError().getErrorCode())
                        .isEqualTo("invalid_token"));
    }

    @Test
    void currentUserProvider_fitnessAuthentication_returnsMappedPrincipal() {
        FitnessJwtAuthenticationToken authentication = (FitnessJwtAuthenticationToken) converter.convert(jwt(
                USER_ID.toString(),
                Map.of("roles", List.of("ADMIN")),
                Map.of()));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        SecurityCurrentUserProvider provider = new SecurityCurrentUserProvider();

        assertThat(provider.currentUser()).contains(authentication.currentUser());
        assertThat(provider.requireCurrentUser().hasRole(ApplicationRole.ADMIN)).isTrue();
    }

    @Test
    void currentUserProvider_emptyContext_returnsEmpty() {
        SecurityCurrentUserProvider provider = new SecurityCurrentUserProvider();

        assertThat(provider.currentUser()).isEmpty();
    }

    private static Jwt jwt(String subject, Map<String, ?> realmAccess, Map<String, ?> resourceAccess) {
        Instant issuedAt = Instant.parse("2026-08-14T12:00:00Z");
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(300))
                .claim("email", "athlete@example.test")
                .claim("email_verified", true)
                .claim("realm_access", realmAccess)
                .claim("resource_access", resourceAccess)
                .build();
    }
}
