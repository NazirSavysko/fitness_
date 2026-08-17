package com.fitness.exercise.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/21 §21.1: {@code exercise} drops the erased account's starred exercises and catalogue
 * proposals, deletes the personal exercises nothing refers to, and keeps the rest with an
 * author-deleted mark so nobody else's programme or history loses a row.
 *
 * <p>Idempotent: a repeated delivery finds no favourites, no proposals, and exercises that are either
 * already gone or already marked.
 */
@Slf4j
@Component("exerciseAccountDeletedListener")
@RequiredArgsConstructor
class AccountDeletedListener {

    private final ErasedAuthorCleanup cleanup;

    @ApplicationModuleListener
    void on(AccountDeleted event) {
        ErasedAuthorCleanup.Outcome outcome = cleanup.cleanUp(event.userId());
        if (outcome.touchedAnything()) {
            log.info("Erased account {}: removed {} favourite(s), {} proposal(s), "
                            + "{} personal exercise(s); kept {} still in use",
                    event.userId(), outcome.favourites(), outcome.proposals(),
                    outcome.deleted(), outcome.kept());
        }
    }
}
