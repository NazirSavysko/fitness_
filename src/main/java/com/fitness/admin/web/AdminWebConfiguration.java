package com.fitness.admin.web;

import com.fitness.admin.internal.service.AdminAuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Puts the audit interceptor in front of everything under {@code /api/*&#47;admin}, whichever module
 * serves it. One registration, and no endpoint anywhere can be added without being logged.
 */
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class AdminWebConfiguration implements WebMvcConfigurer {

    private final AdminAuditLog audit;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdminAuditInterceptor(audit)).addPathPatterns("/api/*/admin/**");
    }
}
