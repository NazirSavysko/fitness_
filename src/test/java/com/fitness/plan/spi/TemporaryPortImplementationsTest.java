package com.fitness.plan.spi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.spi.temporary.TemporaryPortImplementation;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

/**
 * The stand-ins are a seam, not a habit. When {@code coaching} and {@code workout} arrive their
 * real adapters replace these, and this test fails the moment a second implementation appears
 * beside a temporary one instead of replacing it.
 */
class TemporaryPortImplementationsTest {

    @Test
    void everyPortHasExactlyOneImplementationAndItIsMarkedTemporary() {
        assertOnlyTemporaryImplementation(CoachingPort.class, "coaching");
        assertOnlyTemporaryImplementation(WorkoutStatusPort.class, "workout");
    }

    private static void assertOnlyTemporaryImplementation(Class<?> port, String replacedBy) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(port));

        Set<Class<?>> implementations = scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(TemporaryPortImplementationsTest::load)
                .collect(Collectors.toSet());

        assertThat(implementations)
                .as("implementations of %s", port.getSimpleName())
                .hasSize(1);
        Class<?> implementation = implementations.iterator().next();
        TemporaryPortImplementation marker =
                implementation.getAnnotation(TemporaryPortImplementation.class);
        assertThat(marker)
                .as("%s must be marked as a temporary stand-in", implementation.getName())
                .isNotNull();
        assertThat(marker.replacedBy()).isEqualTo(replacedBy);
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
