package com.fitness.auth.internal.domain;

public enum AccountStatus {
    PENDING_VERIFICATION,
    ACTIVE,
    BLOCKED,
    DELETION_REQUESTED,
    DELETED
}
