package com.fitness.auth.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;

class AccessTokenAuthenticationConverterTest {

    /** docs/31 decision 59: no test depends on the real clock. These tokens only have to carry a
     * consistent issued/expiry pair for the converter to read; the instant itself is arbitrary. */
    private static final Instant ISSUED_AT = Instant.parse("2026-08-14T12:00:00Z");

    private final AccessTokenAuthenticationConverter converter = new AccessTokenAuthenticationConverter();

    @Test
    void verifiedAccount_receivesRolesAndTheVerifiedEmailAuthority() {
        var authentication = converter.convert(token(true, List.of("USER", "TRAINER")));

        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_TRAINER", "EMAIL_VERIFIED");
    }

    /** An unverified account is authenticated but never carries the authority verified-only
     *  endpoints require. That distinction lives here, not in scattered conditionals. */
    @Test
    void unverifiedAccount_doesNotReceiveTheVerifiedEmailAuthority() {
        var authentication = converter.convert(token(false, List.of("USER")));

        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER");
    }

    @Test
    void unknownRoleName_grantsNothing() {
        var authentication = converter.convert(token(true, List.of("USER", "SUPERUSER")));

        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_USER", "EMAIL_VERIFIED");
    }

    @Test
    void nonUuidSubject_isRejected() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("not-a-uuid")
                .claim("email", "member@example.test")
                .claim("email_verified", true)
                .claim("roles", List.of("USER"))
                .issuedAt(ISSUED_AT)
                .expiresAt(ISSUED_AT.plusSeconds(900))
                .build();

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    private static Jwt token(boolean emailVerified, List<String> roles) {
        return Jwt.withTokenValue("token")
                .headers(headers -> headers.put("alg", "RS256"))
                .claims((Map<String, Object> claims) -> {
                    claims.put("sub", UUID.randomUUID().toString());
                    claims.put("email", "member@example.test");
                    claims.put("email_verified", emailVerified);
                    claims.put("roles", roles);
                })
                .issuedAt(ISSUED_AT)
                .expiresAt(ISSUED_AT.plusSeconds(900))
                .build();
    }
}
