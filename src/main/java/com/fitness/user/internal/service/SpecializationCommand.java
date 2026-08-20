package com.fitness.user.internal.service;

/**
 * An administrator's change to the specialisation catalogue (docs/13 §13.1).
 *
 * <p>The code is read on create and rejected on update: profiles and the directory filter key on
 * it, so renaming one silently detaches every trainer who chose it.
 */
public record SpecializationCommand(String code, String name, int sortOrder, boolean active) {
}
