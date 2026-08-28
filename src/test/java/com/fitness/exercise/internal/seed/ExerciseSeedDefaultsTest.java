package com.fitness.exercise.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * The configuration the README's three-command start actually resolves to.
 *
 * <p>This is a regression test with a story. The starter catalogue was added to
 * {@code application.yaml} as the default source for the {@code exercise-seed} profile, but an older
 * {@code application-exercise-seed.yaml} still declared the same keys with an empty default — and a
 * profile-specific <em>file</em> outranks a profile document inside {@code application.yaml}. The
 * result was that the documented command started, refused with "exercise-seed requires
 * FITNESS_EXERCISE_SEED_SOURCE", and left the catalogue empty: precisely what docs/30 §30.4 step 2
 * counts as not done.
 *
 * <p>Unlike {@link ExerciseSeedPropertiesProfileTest}, which checks the record's own defaults, this
 * one loads the real configuration files.
 */
class ExerciseSeedDefaultsTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(SeedPropertiesScan.class)
            .withPropertyValues("spring.profiles.active=exercise-seed");

    @Test
    @DisplayName("The shipped configuration seeds the starter catalogue with nothing set by hand")
    void theProfileDefaultsToTheStarterCatalogue() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ExerciseSeedProperties.class);
            ExerciseSeedProperties properties = context.getBean(ExerciseSeedProperties.class);

            assertThat(properties.source())
                    .as("the profile has to import something without a downloaded dataset")
                    .isEqualTo("classpath:exercise-seed/starter-catalogue.json");
            assertThat(properties.failOnMissingImage())
                    .as("the starter catalogue carries no images, so the check that catches a "
                            + "half-finished download must be off for it")
                    .isFalse();
            assertThat(properties.mapping()).isNotBlank();
        });
    }

    /** An explicit dataset still overrides the default — that is what the README documents. */
    @Test
    void anExplicitSourceStillWins() {
        contextRunner
                .withPropertyValues("fitness.exercise.seed.source=/datasets/exercises.json")
                .run(context -> assertThat(context.getBean(ExerciseSeedProperties.class).source())
                        .isEqualTo("/datasets/exercises.json"));
    }

    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan(basePackageClasses = ExerciseSeedProperties.class)
    static class SeedPropertiesScan {
    }
}
