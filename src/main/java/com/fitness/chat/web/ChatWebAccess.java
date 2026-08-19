package com.fitness.chat.web;

import com.fitness.auth.api.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The only check the transport layer performs. docs/02 §2.5 keeps an unverified account out of every
 * interaction with a trainer, chat included; who may read which conversation is decided in the
 * service layer, where the data is owned.
 */
@Component("chatWebAccess")
@RequiredArgsConstructor
public class ChatWebAccess {

    private final CurrentUserProvider currentUserProvider;

    public boolean emailVerified() {
        return currentUserProvider.requireCurrentUser().emailVerified();
    }
}
