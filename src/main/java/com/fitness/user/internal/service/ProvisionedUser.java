package com.fitness.user.internal.service;

import java.util.UUID;

public record ProvisionedUser(UUID userId, boolean newlyCreated) {
}
