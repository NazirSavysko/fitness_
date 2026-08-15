package com.fitness.auth.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.auth.web.dto.AuthResponses;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * A structural check rather than a behavioural one: no response shape of the auth module may carry
 * a password, a hash or a refresh token. Adding such a field is easy and the leak it causes is not
 * visible in any single test, so the shapes themselves are asserted.
 */
class AuthSecrecyContractTest {

    private static final List<String> FORBIDDEN = List.of(
            "password", "passwordhash", "hash", "refreshtoken", "token_hash", "secret");

    @Test
    void noResponseRecordExposesASecret() {
        List<Class<?>> responses = List.of(
                AuthResponses.RegisteredResponse.class,
                AuthResponses.AccessTokenResponse.class,
                AuthResponses.SessionResponse.class,
                AuthResponses.SessionListResponse.class);

        for (Class<?> response : responses) {
            assertThat(response.isRecord()).as("%s is a record", response.getSimpleName()).isTrue();
            List<String> components = Arrays.stream(response.getRecordComponents())
                    .map(RecordComponent::getName)
                    .map(name -> name.toLowerCase(Locale.ROOT))
                    .toList();
            assertThat(components)
                    .as("%s must not expose a secret", response.getSimpleName())
                    .noneMatch(FORBIDDEN::contains);
        }
    }

    /** The access token response carries the access token and nothing that identifies a session. */
    @Test
    void theAccessTokenResponseCarriesOnlyTheBearerToken() {
        assertThat(Arrays.stream(AuthResponses.AccessTokenResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList())
                .containsExactly("accessToken", "tokenType", "expiresInSeconds");
    }
}
