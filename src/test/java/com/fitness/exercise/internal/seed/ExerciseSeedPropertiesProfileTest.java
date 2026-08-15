package com.fitness.exercise.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class ExerciseSeedPropertiesProfileTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(SeedPropertiesScan.class);

    @Test
    void normalContextDoesNotRegisterSeedCommandProperties() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(ExerciseSeedProperties.class));
    }

    @Test
    void explicitSeedProfileRegistersSafeDefaults() {
        contextRunner
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("exercise-seed"))
                .run(context -> {
                    assertThat(context).hasSingleBean(ExerciseSeedProperties.class);
                    ExerciseSeedProperties properties = context.getBean(ExerciseSeedProperties.class);
                    assertThat(properties.source()).isEmpty();
                    assertThat(properties.maxSourceBytes()).isPositive();
                    assertThat(properties.maxImageBytes()).isPositive();
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan(basePackageClasses = ExerciseSeedProperties.class)
    static class SeedPropertiesScan {
    }
}
