package com.fitness.user.internal.service;

import java.util.UUID;

public record SpecializationView(UUID id, String code, String name, int sortOrder) {
}
