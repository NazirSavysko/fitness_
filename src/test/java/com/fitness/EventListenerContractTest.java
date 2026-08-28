package com.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The shape every module listener has to have.
 *
 * <p>Written after an application that would not start. {@code @ApplicationModuleListener} already
 * carries {@code @Transactional(REQUIRES_NEW)} on top of {@code @TransactionalEventListener}, and
 * Spring refuses a transactional event listener that also declares a plain {@code @Transactional}:
 * the listener runs after the original transaction committed, so joining "the" transaction is not a
 * thing it can do. Adding the annotation looks harmless in review and fails at startup, which is a
 * poor place to find out.
 */
class EventListenerContractTest {

    @Test
    @DisplayName("No module listener declares @Transactional as well")
    void moduleListenersDoNotRedeclareTheirTransaction() {
        List<String> offenders = new ArrayList<>();
        for (Method listener : moduleListeners()) {
            Transactional transactional = listener.getAnnotation(Transactional.class);
            if (transactional == null) {
                continue;
            }
            if (transactional.propagation() != Propagation.REQUIRES_NEW
                    && transactional.propagation() != Propagation.NOT_SUPPORTED) {
                offenders.add(listener.getDeclaringClass().getSimpleName() + "#" + listener.getName());
            }
        }

        assertThat(offenders)
                .as("""
                        @ApplicationModuleListener already runs in a new transaction after the
                        business commit. Declaring @Transactional as well makes the context refuse
                        to start: "must not be annotated with @Transactional unless when declared
                        as REQUIRES_NEW or NOT_SUPPORTED".""")
                .isEmpty();
    }

    /** A listener takes exactly the event, so the type it subscribes to is never ambiguous. */
    @Test
    void everyModuleListenerTakesExactlyOneEvent() {
        for (Method listener : moduleListeners()) {
            assertThat(listener.getParameterCount())
                    .as("%s#%s", listener.getDeclaringClass().getSimpleName(), listener.getName())
                    .isEqualTo(1);
        }
    }

    /** The sweep is worthless if it finds nothing: every module publishes and subscribes. */
    @Test
    void theSweepFindsTheListenersTheApplicationActuallyHas() {
        assertThat(moduleListeners()).hasSizeGreaterThan(10);
    }

    private static List<Method> moduleListeners() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));

        List<Method> listeners = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.fitness")) {
            Class<?> type = load(definition.getBeanClassName());
            Arrays.stream(type.getDeclaredMethods())
                    .filter(method -> method.getAnnotation(ApplicationModuleListener.class) != null)
                    .forEach(listeners::add);
        }
        return listeners;
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
