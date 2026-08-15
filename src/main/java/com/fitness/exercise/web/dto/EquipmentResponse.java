package com.fitness.exercise.web.dto;

import java.util.UUID;

public record EquipmentResponse(UUID id, String code, String name, boolean active, int orderIndex) {
}
