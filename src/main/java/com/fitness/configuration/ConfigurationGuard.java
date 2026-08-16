package com.fitness.configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Refuses to start on a configuration that would fail later, or worse, quietly succeed against the
 * wrong thing.
 *
 * <p>Runs as an {@link InitializingBean} so it fires while the context is still being built —
 * before the datasource, the mail sender or anything else opens a connection (docs/28 §28.7).
 *
 * <p>Every message names the variable, says what it is for, and points at {@code .env.example}. A
 * stack trace about a null field is not a message: the person reading it at three in the morning
 * did not write this code and should not have to.
 */
@Component
public class ConfigurationGuard implements InitializingBean {

    static final String PROD = "prod";
    private static final String HELP = "See .env.example and docs/28-configuration.md.";

    private final Environment environment;

    public ConfigurationGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> problems = new ArrayList<>();
        problems.addAll(signingKeyProblems());
        if (isProduction()) {
            problems.addAll(productionProblems());
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(report(problems));
        }
    }

    /**
     * docs/28 §28.6: exactly one of the two ways of supplying the signing key. Both means it is
     * ambiguous which one is live; neither means tokens cannot be signed at all.
     */
    private List<String> signingKeyProblems() {
        boolean path = isSet("app.auth.private-key-path");
        boolean base64 = isSet("app.auth.private-key-base64");
        if (path && base64) {
            return List.of(
                    "AUTH_PRIVATE_KEY_PATH and AUTH_PRIVATE_KEY_BASE64 are both set. "
                            + "Supply the RS256 signing key exactly one way, so it is clear which "
                            + "key is actually in use. " + HELP);
        }
        if (!path && !base64) {
            return List.of(
                    "Neither AUTH_PRIVATE_KEY_PATH nor AUTH_PRIVATE_KEY_BASE64 is set. "
                            + "The application signs its own access tokens and cannot start without "
                            + "a key. Generate one with "
                            + "'openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 "
                            + "-out keys/app-private.pem'. " + HELP);
        }
        if (path && !isSet("app.auth.public-key-path")) {
            return List.of("AUTH_PUBLIC_KEY_PATH is required alongside AUTH_PRIVATE_KEY_PATH. " + HELP);
        }
        if (base64 && !isSet("app.auth.public-key-base64")) {
            return List.of(
                    "AUTH_PUBLIC_KEY_BASE64 is required alongside AUTH_PRIVATE_KEY_BASE64. " + HELP);
        }
        return List.of();
    }

    /**
     * docs/28 §28.5: a development shortcut must be impossible under {@code prod}, not merely
     * switched off, and a development default left in place is the same class of mistake.
     */
    private List<String> productionProblems() {
        List<String> problems = new ArrayList<>();
        if (environment.getProperty("app.auth.dev-auto-verify-email", Boolean.class, false)) {
            problems.add(
                    "AUTH_DEV_AUTO_VERIFY_EMAIL is enabled under the prod profile. It marks every "
                            + "address verified on registration, which is a complete authentication "
                            + "bypass. Set it to false or drop the variable. " + HELP);
        }
        forbidDevelopmentDefault(problems, "spring.datasource.password",
                "FITNESS_DB_PASSWORD", "fitness_dev_only_change_me");
        forbidDevelopmentDefault(problems, "app.storage.secret-key",
                "S3_SECRET_KEY", "fitness-local-secret-change-me");
        forbidDevelopmentDefault(problems, "app.storage.access-key", "S3_ACCESS_KEY", "fitness-local");
        forbidLocalhost(problems, "app.url.public-url", "APP_PUBLIC_URL");
        forbidLocalhost(problems, "app.url.frontend-url", "APP_FRONTEND_URL");

        String actuator = environment.getProperty("management.endpoints.web.exposure.include", "");
        if (actuator.contains("env") || actuator.contains("configprops") || actuator.contains("*")) {
            problems.add(
                    "ACTUATOR_ENDPOINTS exposes '" + actuator + "' under the prod profile. Endpoints "
                            + "that print the environment or the resolved configuration would publish "
                            + "every secret this application holds. " + HELP);
        }
        return problems;
    }

    private void forbidDevelopmentDefault(
            List<String> problems, String property, String variable, String developmentValue) {
        if (developmentValue.equals(environment.getProperty(property))) {
            problems.add(
                    variable + " still holds the value shipped in .env.example for local development. "
                            + "Set a real one before running in production. " + HELP);
        }
    }

    private void forbidLocalhost(List<String> problems, String property, String variable) {
        String value = environment.getProperty(property, "");
        if (value.contains("localhost") || value.contains("127.0.0.1")) {
            problems.add(
                    variable + " points at '" + value + "' under the prod profile. Links built from "
                            + "it go out in emails and would be unreachable. " + HELP);
        }
    }

    private boolean isProduction() {
        return Arrays.asList(environment.getActiveProfiles()).contains(PROD);
    }

    private boolean isSet(String property) {
        String value = environment.getProperty(property);
        return value != null && !value.isBlank();
    }

    private static String report(List<String> problems) {
        StringBuilder message = new StringBuilder("\n\n")
                .append("=".repeat(78))
                .append("\n  The application cannot start: its configuration is incomplete.\n")
                .append("=".repeat(78))
                .append('\n');
        for (int index = 0; index < problems.size(); index++) {
            message.append("\n  ").append(index + 1).append(". ").append(problems.get(index)).append('\n');
        }
        return message.append("\n").append("=".repeat(78)).append('\n').toString();
    }
}
