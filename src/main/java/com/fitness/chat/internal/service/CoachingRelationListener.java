package com.fitness.chat.internal.service;

import com.fitness.coaching.api.event.CoachingRelationEnded;
import com.fitness.coaching.api.event.CoachingRelationEstablished;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.3 and §21.4. {@code coaching} announces what happened to a collaboration and this
 * module decides what that means for the conversation — {@code coaching} knows nothing about
 * messages.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class CoachingRelationListener {

    private final ConversationService conversations;

    /** docs/10 §10.2: a repeat collaboration continues the same conversation rather than starting one. */
    @ApplicationModuleListener
    void on(CoachingRelationEstablished event) {
        conversations.openFor(event.trainerUserId(), event.clientUserId());
    }

    /**
     * <strong>Nothing is deleted here.</strong> The trainer's access disappears because
     * {@link ChatAccess} asks {@code coaching} on every request and the answer has just changed —
     * which is the whole reason this module keeps no copy of the relationship state. The client
     * keeps the conversation and everything in it.
     *
     * <p>The listener exists all the same: it is the place the intent is written down, and it logs
     * the moment access changed, which is the first thing anybody investigating a complaint wants.
     */
    @ApplicationModuleListener
    void on(CoachingRelationEnded event) {
        log.info("Trainer {} lost access to the conversation with client {}; nothing was deleted",
                event.trainerUserId(), event.clientUserId());
    }
}
