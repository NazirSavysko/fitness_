package com.fitness.auth.internal.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class AuthConfigurationGuardTest {

    @Test
    void autoVerifyOutsideDevelopment_refusesToStart() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatThrownBy(() -> new AuthConfigurationGuard(properties(true), environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dev-auto-verify-email");
    }

    @Test
    void autoVerifyInDevelopment_isAllowed() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");

        assertThatCode(() -> new AuthConfigurationGuard(properties(true), environment).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void defaultConfigurationInProduction_isAllowed() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatCode(() -> new AuthConfigurationGuard(properties(false), environment).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    private static AuthProperties properties(boolean devAutoVerifyEmail) {
        return new AuthProperties(
                "fitness-app",
                "fitness-api",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                "./keys/app-private.pem",
                "./keys/app-public.pem",
                "",
                "",
                devAutoVerifyEmail);
    }
}
