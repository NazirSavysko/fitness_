package com.fitness.coaching.internal.service;

import java.util.UUID;

/**
 * Internal to the module: raised on every status transition purely so the cache can be dropped
 * after the transaction commits. It never leaves {@code coaching}; the four events other modules
 * listen to live in {@code coaching.api.event}.
 */
record RelationStatusChanged(UUID trainerUserId, UUID clientUserId) {
}
