package com.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * docs/03 §3.7. The optimistic-concurrency policy, pinned so that it cannot drift one endpoint at a
 * time.
 *
 * <p>{@code If-Match} was real but undocumented: {@code PATCH /api/v1/me/profile} failed without it
 * and nothing said so, while the plan builder, the workout submission and the coaching transitions
 * required nothing. Neither list was written down, so neither could be checked.
 *
 * <p>The rule is in docs/03 §3.7 and docs/22 §22.5: <strong>an endpoint that replaces a resource the
 * client read first requires the version it read.</strong> Narrow structural commands and state
 * transitions do not, because their own invariants already reject a stale request rather than
 * silently applying it.
 *
 * <p>This test does not enforce the reasoning — it cannot. It enforces that changing the answer for
 * any endpoint is a deliberate edit here, next to the document that explains why.
 */
class OptimisticConcurrencyPolicyTest {

    /**
     * Every endpoint that requires {@code If-Match}. Each one replaces a whole resource that its
     * owner read first, so a second writer would otherwise erase the first without either noticing.
     */
    private static final Set<String> REQUIRES_IF_MATCH = new TreeSet<>(Set.of(
            // A person's own forms.
            "ProfileController#patchProfile",
            "ProfileController#setPhoto",
            "ProfileController#clearPhoto",
            "SettingsController#patchSettings",
            "TrainerProfileController#patchTrainerProfile",
            // An exercise card, editable by its author and by an administrator.
            "ExerciseCatalogController#update",
            "ExerciseCatalogController#hide",
            "ExerciseCatalogController#restore",
            "ExerciseCatalogController#delete",
            "AdminExerciseController#update",
            "AdminExerciseController#hide",
            "AdminExerciseController#restore",
            "AdminExerciseController#delete",
            "AdminExerciseController#upsertTranslation",
            // A catalogue proposal, which its author and a reviewer can both move.
            "ExerciseSubmissionController#withdraw",
            "AdminExerciseSubmissionController#accept",
            "AdminExerciseSubmissionController#reject"
    ));

    @Test
    @DisplayName("Exactly the documented endpoints require If-Match")
    void theRequiringEndpointsAreTheDocumentedOnes() {
        assertThat(mutatingEndpointsRequiringIfMatch())
                .as("""
                        A mutating endpoint changed its optimistic-concurrency answer.
                        If that was deliberate, update this list and docs/03 §3.7 together.
                        If it was not, the endpoint is either losing updates silently or
                        demanding a header nobody documented.""")
                .isEqualTo(REQUIRES_IF_MATCH);
    }

    private static Set<String> mutatingEndpointsRequiringIfMatch() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        return scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(OptimisticConcurrencyPolicyTest::load)
                .flatMap(controller -> Arrays.stream(controller.getDeclaredMethods())
                        .filter(OptimisticConcurrencyPolicyTest::isMutating)
                        .filter(OptimisticConcurrencyPolicyTest::takesIfMatch)
                        .map(method -> controller.getSimpleName() + "#" + method.getName()))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static boolean isMutating(Method method) {
        return AnnotationUtils.findAnnotation(method, PatchMapping.class) != null
                || AnnotationUtils.findAnnotation(method, PutMapping.class) != null
                || AnnotationUtils.findAnnotation(method, PostMapping.class) != null
                || AnnotationUtils.findAnnotation(method, DeleteMapping.class) != null;
    }

    private static boolean takesIfMatch(Method method) {
        for (Parameter parameter : method.getParameters()) {
            RequestHeader header = parameter.getAnnotation(RequestHeader.class);
            if (header != null && HttpHeaders.IF_MATCH.equalsIgnoreCase(header.value())) {
                return true;
            }
        }
        return false;
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
