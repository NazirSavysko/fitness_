package com.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ArchitectureTest {

    @Test
    void modules_followDeclaredDependencies() {
        String property = "spring.modulith.detection-strategy";
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, "explicitly-annotated");
            ApplicationModules modules = ApplicationModules.of(FitnessApplication.class);

            assertThat(modules.stream()
                    .map(module -> module.getIdentifier().toString())
                    .collect(java.util.stream.Collectors.toSet()))
                    .isEqualTo(Set.of("auth", "shared", "user"));
            modules.verify();
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
        }
    }
}
