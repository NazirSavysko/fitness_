package com.fitness.admin.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * docs/13 §13.4: <strong>the reason is mandatory.</strong> {@code @NotBlank} rather than
 * {@code @NotNull}, because a space is not a reason and the blocked person has to be able to read
 * it.
 */
public record BlockAccountRequest(@NotBlank @Size(max = 1000) String reason) {
}
