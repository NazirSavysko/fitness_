package com.fitness.auth.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.token.JwtIssuer;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * The verifying half, exercised exactly as it runs in production. Each case is a way a hand-rolled
 * resource server is bypassed in practice: a rewritten payload, a stale token, somebody else's key,
 * a token minted for another audience or issuer, and the unsigned-token trick.
 */
class AccessTokenValidationTest {

    private static final String ISSUER = "fitness-app";
    private static final String AUDIENCE = "fitness-api";
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Instant NOW = Instant.parse("2026-08-15T10:00:00Z");

    private final RsaKeyPairLoader.RsaKeyPair keyPair = RsaKeyPairLoader.generate();
    private final JwtDecoder decoder =
            JwtSecurityConfiguration.decoder(
                    keyPair.publicKey(), ISSUER, AUDIENCE, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void validToken_carriesOnlyIdentityEmailAndRoles() {
        String token = issue(keyPair, ISSUER, AUDIENCE, NOW);

        var jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(ACCOUNT_ID.toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("TRAINER", "USER");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("member@example.test");
        assertThat(jwt.getClaims()).doesNotContainKeys("firstName", "photo", "height", "weight");
    }

    @Test
    void tamperedPayload_isRejected() {
        String token = issue(keyPair, ISSUER, AUDIENCE, NOW);
        String[] parts = token.split("\\.");
        String payload = new String(
                Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String tampered = payload.replace("\"roles\":[\"TRAINER\",\"USER\"]", "\"roles\":[\"ADMIN\"]");
        String forged = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(tampered.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_isRejected() {
        String token = issue(keyPair, ISSUER, AUDIENCE, NOW.minus(Duration.ofHours(2)));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void tokenSignedWithAnotherKey_isRejected() {
        String token = issue(RsaKeyPairLoader.generate(), ISSUER, AUDIENCE, NOW);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenForAnotherAudience_isRejected() {
        String token = issue(keyPair, ISSUER, "some-other-api", NOW);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenFromAnotherIssuer_isRejected() {
        String token = issue(keyPair, "not-fitness-app", AUDIENCE, NOW);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void unsignedAlgNoneToken_isRejected() {
        String header = encode("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = encode("""
                {"iss":"fitness-app","sub":"%s","aud":["fitness-api"],\
                "exp":%d,"iat":%d,"email":"member@example.test",\
                "email_verified":true,"roles":["ADMIN"]}"""
                .formatted(ACCOUNT_ID, NOW.plusSeconds(900).getEpochSecond(), NOW.getEpochSecond()));

        assertThatThrownBy(() -> decoder.decode(header + "." + payload + "."))
                .isInstanceOf(JwtException.class);
    }

    private static String encode(String json) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static String issue(
            RsaKeyPairLoader.RsaKeyPair keyPair,
            String issuer,
            String audience,
            Instant issuedAt) {
        RSAKey rsaKey = new RSAKey.Builder(keyPair.publicKey())
                .privateKey(keyPair.privateKey())
                .keyID(UUID.randomUUID().toString())
                .build();
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(rsaKey)));
        AuthProperties properties = new AuthProperties(
                issuer,
                audience,
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                "./keys/app-private.pem",
                "./keys/app-public.pem",
                "",
                "",
                false);
        JwtIssuer jwtIssuer = new JwtIssuer(
                encoder, properties, Clock.fixed(issuedAt, ZoneOffset.UTC));
        return jwtIssuer.issueAccessToken(
                ACCOUNT_ID,
                "member@example.test",
                true,
                Set.of(ApplicationRole.USER, ApplicationRole.TRAINER));
    }
}
