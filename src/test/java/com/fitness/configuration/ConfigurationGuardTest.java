package com.fitness.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * docs/28 §28.7. Every message has to name the variable and say what it is for: the person reading
 * it at three in the morning did not write this code.
 */
class ConfigurationGuardTest {

    private static final Map<String, String> KEY_BY_PATH = Map.of(
            "app.auth.private-key-path", "./keys/app-private.pem",
            "app.auth.public-key-path", "./keys/app-public.pem");

    @Test
    void supplyingTheSigningKeyBothWaysIsRefused() {
        MockEnvironment environment = environment(KEY_BY_PATH);
        environment.setProperty("app.auth.private-key-base64", "AAAA");

        assertThatThrownBy(() -> new ConfigurationGuard(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AUTH_PRIVATE_KEY_PATH")
                .hasMessageContaining("AUTH_PRIVATE_KEY_BASE64")
                .hasMessageContaining("exactly one way")
                .hasMessageContaining(".env.example");
    }

    @Test
    void supplyingTheSigningKeyNeitherWayIsRefused() {
        assertThatThrownBy(() -> new ConfigurationGuard(environment(Map.of())).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Neither AUTH_PRIVATE_KEY_PATH nor AUTH_PRIVATE_KEY_BASE64")
                .hasMessageContaining("openssl")
                .hasMessageContaining(".env.example");
    }

    @Test
    void eitherWayOnItsOwnIsAccepted() {
        assertThatCode(() -> new ConfigurationGuard(environment(KEY_BY_PATH)).afterPropertiesSet())
                .doesNotThrowAnyException();

        assertThatCode(() -> new ConfigurationGuard(environment(Map.of(
                "app.auth.private-key-base64", "AAAA",
                "app.auth.public-key-base64", "BBBB"))).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void aHalfSuppliedPairIsRefused() {
        assertThatThrownBy(() -> new ConfigurationGuard(environment(Map.of(
                "app.auth.private-key-path", "./keys/app-private.pem"))).afterPropertiesSet())
                .hasMessageContaining("AUTH_PUBLIC_KEY_PATH is required");

        assertThatThrownBy(() -> new ConfigurationGuard(environment(Map.of(
                "app.auth.private-key-base64", "AAAA"))).afterPropertiesSet())
                .hasMessageContaining("AUTH_PUBLIC_KEY_BASE64 is required");
    }

    @Test
    void aDevelopmentFlagUnderProductionStopsTheApplication() {
        MockEnvironment environment = environment(KEY_BY_PATH);
        environment.setActiveProfiles(ConfigurationGuard.PROD);
        environment.setProperty("app.auth.dev-auto-verify-email", "true");
        environment.setProperty("app.url.public-url", "https://fitness.example.com");
        environment.setProperty("app.url.frontend-url", "https://fitness.example.com");

        assertThatThrownBy(() -> new ConfigurationGuard(environment).afterPropertiesSet())
                .hasMessageContaining("AUTH_DEV_AUTO_VERIFY_EMAIL")
                .hasMessageContaining("authentication bypass");
    }

    @Test
    void developmentDefaultsLeftInPlaceUnderProductionStopTheApplication() {
        MockEnvironment environment = environment(KEY_BY_PATH);
        environment.setActiveProfiles(ConfigurationGuard.PROD);
        environment.setProperty("spring.datasource.password", "fitness_dev_only_change_me");
        environment.setProperty("app.storage.secret-key", "fitness-local-secret-change-me");
        environment.setProperty("app.url.public-url", "http://localhost:8080");
        environment.setProperty("app.url.frontend-url", "https://fitness.example.com");

        assertThatThrownBy(() -> new ConfigurationGuard(environment).afterPropertiesSet())
                .satisfies(failure -> assertThat(failure.getMessage())
                        .contains("FITNESS_DB_PASSWORD")
                        .contains("S3_SECRET_KEY")
                        .contains("APP_PUBLIC_URL"));
    }

    @Test
    void anActuatorEndpointThatWouldPrintTheConfigurationIsRefusedUnderProduction() {
        MockEnvironment environment = environment(KEY_BY_PATH);
        environment.setActiveProfiles(ConfigurationGuard.PROD);
        environment.setProperty("management.endpoints.web.exposure.include", "health,env");
        environment.setProperty("app.url.public-url", "https://fitness.example.com");
        environment.setProperty("app.url.frontend-url", "https://fitness.example.com");

        assertThatThrownBy(() -> new ConfigurationGuard(environment).afterPropertiesSet())
                .hasMessageContaining("ACTUATOR_ENDPOINTS")
                .hasMessageContaining("every secret");
    }

    /** A refusal names variables; it must never quote the value of a secret back at the log. */
    @Test
    void noSecretValueAppearsInAFailureMessage() {
        MockEnvironment environment = environment(KEY_BY_PATH);
        environment.setActiveProfiles(ConfigurationGuard.PROD);
        environment.setProperty("spring.datasource.password", "fitness_dev_only_change_me");
        environment.setProperty("app.storage.secret-key", "fitness-local-secret-change-me");
        environment.setProperty("app.url.public-url", "https://fitness.example.com");
        environment.setProperty("app.url.frontend-url", "https://fitness.example.com");

        assertThatThrownBy(() -> new ConfigurationGuard(environment).afterPropertiesSet())
                .satisfies(failure -> assertThat(failure.getMessage())
                        .doesNotContain("fitness_dev_only_change_me")
                        .doesNotContain("fitness-local-secret-change-me"));
    }

    private static MockEnvironment environment(Map<String, String> properties) {
        MockEnvironment environment = new MockEnvironment();
        properties.forEach(environment::setProperty);
        return environment;
    }
}
