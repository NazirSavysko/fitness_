package com.fitness.coaching.web;

import com.fitness.auth.api.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Puts the client-access guard in front of everything under {@code /api/*&#47;clients/**}. One
 * registration, and no module can serve somebody else's data without being asked the question first.
 */
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class CoachingWebConfiguration implements WebMvcConfigurer {

    /** Every route that names a client. {@code ClientAccessRoutesTest} keeps this honest. */
    static final String CLIENT_ROUTES = "/api/*/clients/**";

    private final ClientAccessGuard guard;
    private final CurrentUserProvider currentUsers;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new ClientAccessInterceptor(guard, currentUsers))
                .addPathPatterns(CLIENT_ROUTES);
    }
}
