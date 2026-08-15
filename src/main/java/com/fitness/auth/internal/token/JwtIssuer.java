package com.fitness.auth.internal.token;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.internal.security.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Issues access tokens. The claim set is exactly the one in {@code docs/27-auth.md} §27.3 —
 * identity, email and roles. A profile field here would force a token reissue on every profile edit
 * and would leak personal data into something we cannot revoke.
 */
@Component
@RequiredArgsConstructor
public class JwtIssuer {

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public String issueAccessToken(UUID accountId, String email, boolean emailVerified, Set<ApplicationRole> roles) {
        Instant issuedAt = clock.instant();
        List<String> roleNames = roles.stream()
                .map(Enum::name)
                .sorted(Comparator.naturalOrder())
                .toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(accountId.toString())
                .audience(List.of(properties.audience()))
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(properties.accessTokenTtl()))
                .id(UUID.randomUUID().toString())
                .claim("email", email)
                .claim("email_verified", emailVerified)
                .claim("roles", roleNames)
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
