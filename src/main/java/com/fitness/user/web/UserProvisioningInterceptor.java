package com.fitness.user.web;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.user.internal.service.UserProvisioningService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
final class UserProvisioningInterceptor implements HandlerInterceptor {

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;

    UserProvisioningInterceptor(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {
        if (handler instanceof HandlerMethod && currentUserProvider.currentUser().isPresent()) {
            provisioningService.ensureCurrentUserProvisioned();
        }
        return true;
    }
}
