package com.fitness.auth.internal.security;

import java.util.Arrays;
import java.util.List;
import org.springframework.core.env.Environment;

/**
 * The single definition of "development" for the auth module. Anything that weakens
 * authentication is allowed only while one of these profiles is active.
 */
public final class DevelopmentProfiles {

    /** docs/28 §28.5: two environments, plus the profile the test run uses. */
    public static final List<String> NAMES = List.of("dev", "test");

    private DevelopmentProfiles() {
    }

    public static boolean isDevelopment(Environment environment) {
        return Arrays.stream(environment.getActiveProfiles()).anyMatch(NAMES::contains);
    }
}
