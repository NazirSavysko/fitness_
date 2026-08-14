package com.fitness.user.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class UserWebConfiguration implements WebMvcConfigurer {

    private final UserProvisioningInterceptor provisioningInterceptor;

    UserWebConfiguration(UserProvisioningInterceptor provisioningInterceptor) {
        this.provisioningInterceptor = provisioningInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(provisioningInterceptor).addPathPatterns("/api/**");
    }
}
