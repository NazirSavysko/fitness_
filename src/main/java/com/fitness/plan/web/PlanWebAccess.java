package com.fitness.plan.web;

import com.fitness.auth.api.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The only check the transport layer performs. Everything about who may edit which programme lives
 * in the service layer, where the data is owned (docs/02 §2.4).
 */
@Component("planWebAccess")
@RequiredArgsConstructor
public class PlanWebAccess {

    private final CurrentUserProvider currentUserProvider;

    public boolean emailVerified() {
        return currentUserProvider.requireCurrentUser().emailVerified();
    }
}
