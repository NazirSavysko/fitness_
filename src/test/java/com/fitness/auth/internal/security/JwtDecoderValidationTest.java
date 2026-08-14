package com.fitness.auth.internal.security;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class JwtDecoderValidationTest {

    private static final String EXPECTED_ISSUER = "http://localhost:8180/realms/fitness";
    private static final String EXPECTED_AUDIENCE = "fitness-api";
    private static KeyPair trustedKeyPair;
    private static KeyPair untrustedKeyPair;

    @BeforeAll
    static void generateKeys() throws NoSuchAlgorithmException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        trustedKeyPair = generator.generateKeyPair();
        untrustedKeyPair = generator.generateKeyPair();
    }

    @Test
    void acceptsTokenWithExpectedIssuerAudienceAndSignature() throws Exception {
        Jwt jwt = decoder().decode(token(trustedKeyPair, EXPECTED_ISSUER, EXPECTED_AUDIENCE));

        assertThat(jwt.getIssuer()).hasToString(EXPECTED_ISSUER);
        assertThat(jwt.getAudience()).containsExactly(EXPECTED_AUDIENCE);
    }

    @Test
    void rejectsTokenWithWrongIssuer() throws Exception {
        String token = token(trustedKeyPair, "http://localhost:8180/realms/other", EXPECTED_AUDIENCE);

        assertThatThrownBy(() -> decoder().decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsTokenWithWrongAudience() throws Exception {
        String token = token(trustedKeyPair, EXPECTED_ISSUER, "another-api");

        assertThatThrownBy(() -> decoder().decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsTokenWithUntrustedSignature() throws Exception {
        String token = token(untrustedKeyPair, EXPECTED_ISSUER, EXPECTED_AUDIENCE);

        assertThatThrownBy(() -> decoder().decode(token))
                .isInstanceOf(JwtException.class);
    }

    private static NimbusJwtDecoder decoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) trustedKeyPair.getPublic()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(EXPECTED_ISSUER),
                new JwtAudienceValidator(EXPECTED_AUDIENCE)));
        return decoder;
    }

    private static String token(KeyPair signingKeyPair, String issuer, String audience) throws Exception {
        Instant now = Instant.now();
        String header = encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"iss\":\"" + issuer
                + "\",\"sub\":\"00000000-0000-0000-0000-000000000001\",\"aud\":[\"" + audience
                + "\"],\"iat\":" + now.getEpochSecond()
                + ",\"exp\":" + now.plusSeconds(300).getEpochSecond() + "}");
        String signingInput = header + "." + payload;

        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(signingKeyPair.getPrivate());
        signature.update(signingInput.getBytes(UTF_8));

        return signingInput + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(UTF_8));
    }
}
