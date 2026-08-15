package com.fitness.exercise.internal.seed;

/** Domain-facing write boundary used only by the explicit catalogue importer. */
public interface SeedExerciseWriter {

    SeedWriteResult upsert(SeedExerciseCommand command);

    long countImported();
}
