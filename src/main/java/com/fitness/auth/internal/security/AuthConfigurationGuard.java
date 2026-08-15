package com.fitness.auth.internal.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Refuses to start when a development-only authentication shortcut is enabled outside a
 * development profile. Such a flag reaching production is a complete authentication bypass,
 * so it is checked before the application accepts a single request.
 */
@Component
@RequiredArgsConstructor
class AuthConfigurationGuard implements InitializingBean {

    private final AuthProperties properties;
    private final Environment environment;

    @Override
    public void afterPropertiesSet() {
        if (properties.devAutoVerifyEmail() && !DevelopmentProfiles.isDevelopment(environment)) {
            throw new IllegalStateException(
                    "app.auth.dev-auto-verify-email is enabled without a development profile "
                            + DevelopmentProfiles.NAMES + ". Refusing to start.");
        }
    }
}
