package com.fitness.user.internal.service;

import com.fitness.user.api.TrainerSpecializationSummary;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One row of the trainer directory (docs/09 §9.1).
 *
 * <p>Deliberately narrower than {@code TrainerPublicProfile}: a list needs enough to choose from, and
 * serving the full card for every result would send the about text and every link of fifty trainers
 * to a phone. The detail view is a separate request, the same split as {@code ExerciseListItem}
 * against {@code ExerciseCard}.
 */
public record TrainerDirectoryEntry(
        UUID userId,
        @Nullable String displayName,
        @Nullable UUID photoMediaId,
        @Nullable Integer experienceYears,
        boolean acceptingClients,
        List<TrainerSpecializationSummary> specializations
) {

    public TrainerDirectoryEntry {
        specializations = List.copyOf(specializations);
    }
}
