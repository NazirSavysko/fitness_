package com.fitness.auth.api;

public enum AccountState {
    PENDING_VERIFICATION,
    ACTIVE,
    BLOCKED,
    DELETION_REQUESTED,
    DELETED
}
