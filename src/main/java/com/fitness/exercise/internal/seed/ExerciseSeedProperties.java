package com.fitness.exercise.internal.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Profile;

@ConfigurationProperties("fitness.exercise.seed")
@Profile("exercise-seed")
public record ExerciseSeedProperties(
        @DefaultValue("") String source,
        @DefaultValue("") String imageBase,
        @DefaultValue("classpath:exercise-seed/free-exercise-db-mapping.properties") String mapping,
        @DefaultValue("true") boolean failOnMissingImage,
        @DefaultValue("16777216") long maxSourceBytes,
        @DefaultValue("10485760") long maxImageBytes
) {

    public ExerciseSeedProperties {
        if (maxSourceBytes <= 0 || maxSourceBytes >= Integer.MAX_VALUE
                || maxImageBytes <= 0 || maxImageBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Seed byte limits must be positive and smaller than 2 GiB");
        }
    }
}
