package com.fitness.auth.internal.security;

import java.time.Clock;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import java.security.interfaces.RSAPublicKey;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * The two halves of token handling meet here, and nowhere else: the encoder needs the private key,
 * the decoder needs only the public one. The decoder is configured exactly as it would be for a
 * token issued by somebody else — no shortcut is taken because the issuer happens to run in this
 * process, which is what keeps a later move to an external provider a configuration change.
 */
@Configuration(proxyBeanMethods = false)
public class JwtSecurityConfiguration {

    @Bean
    RsaKeyPairLoader.RsaKeyPair authRsaKeyPair(
            AuthProperties properties,
            ResourceLoader resourceLoader,
            Environment environment) {
        return RsaKeyPairLoader.load(
                properties, resourceLoader, DevelopmentProfiles.isDevelopment(environment));
    }

    @Bean
    JwtEncoder jwtEncoder(RsaKeyPairLoader.RsaKeyPair keyPair) {
        RSAKey rsaKey = new RSAKey.Builder(keyPair.publicKey())
                .privateKey(keyPair.privateKey())
                .keyID(UUID.nameUUIDFromBytes(keyPair.publicKey().getEncoded()).toString())
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(rsaKey)));
    }

    @Bean
    JwtDecoder jwtDecoder(RsaKeyPairLoader.RsaKeyPair keyPair, AuthProperties properties, Clock clock) {
        return decoder(keyPair.publicKey(), properties.issuer(), properties.audience(), clock);
    }

    /** Package-visible so the security tests build the production decoder, not an imitation of it. */
    static JwtDecoder decoder(RSAPublicKey publicKey, String issuer, String audience, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        // Built by hand rather than through JwtValidators.createDefaultWithValidators, which
        // constructs its own timestamp validator on the system clock and gives no way to reach it.
        // docs/31 decision 59: a test that reads the wall clock passes for a day and fails after.
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps,
                new JwtIssuerValidator(issuer),
                new JwtClaimValidator<List<String>>(
                        "aud", audiences -> audiences != null && audiences.contains(audience))));
        return decoder;
    }

    /**
     * BCrypt cost 12 behind the prefixed delegating format, so the algorithm can be replaced later
     * without a data migration. Password hashing is Spring Security's job; we only choose the cost.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put("bcrypt", new BCryptPasswordEncoder(12));
        return new DelegatingPasswordEncoder("bcrypt", encoders);
    }
}
