package com.fitness.user.internal.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a client is looking for in the trainer directory (docs/09 §9.1).
 *
 * <p>The name fragment is turned into a SQL pattern here, once, so no caller has to remember to
 * escape it and no wildcard a person typed into a search box changes the meaning of the query.
 */
public record TrainerSearchQuery(
        @Nullable String namePattern,
        List<UUID> specializationIds,
        boolean acceptingClientsOnly
) {

    public TrainerSearchQuery {
        specializationIds = List.copyOf(specializationIds);
    }

    public static TrainerSearchQuery of(
            @Nullable String name,
            @Nullable List<UUID> specializationIds,
            boolean acceptingClientsOnly
    ) {
        return new TrainerSearchQuery(
                pattern(name),
                specializationIds == null ? List.of() : specializationIds,
                acceptingClientsOnly);
    }

    /**
     * A contains-match, with the wildcards a person may have typed neutralised. Left as null when
     * there is nothing to search for, which the query reads as "no name filter" rather than as a
     * pattern matching everything.
     */
    private static @Nullable String pattern(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String escaped = name.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }
}
