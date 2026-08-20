package com.fitness.admin.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The architecture test docs/53 §7 asks for: <strong>every mutating administrative endpoint
 * produces a log entry.</strong>
 *
 * <p>It does not check twelve endpoints for twelve calls to a logger — that is the arrangement the
 * requirement exists to avoid. It checks the one thing that makes the guarantee hold: every mutating
 * handler mapped under {@code /admin} falls inside the path pattern
 * {@code AdminWebConfiguration} registers the interceptor for. Miss the pattern and an endpoint is
 * unlogged; match it and no author can forget.
 *
 * <p>It also holds across modules, which is the point: the catalogue endpoints live in
 * {@code exercise} and the specialisations in {@code user}, and neither may call into {@code admin}.
 */
class AdminAuditCoverageTest {

    /** The pattern registered in {@link AdminWebConfiguration}. */
    private static final String INTERCEPTED = "/api/*/admin/**";

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    @Test
    @DisplayName("Every mutating admin endpoint, in any module, is covered by the audit interceptor")
    void everyMutatingAdminEndpointIsIntercepted() {
        List<String> uncovered = adminEndpoints().stream()
                .filter(route -> !MATCHER.match(INTERCEPTED, concreteFormOf(route)))
                .toList();

        assertThat(uncovered)
                .as("""
                        A mutating endpoint under /admin is not covered by the audit interceptor,
                        so an administrative action would go unrecorded. See docs/13 §13.3.""")
                .isEmpty();
    }

    /** A sanity check on the test itself: it would be worthless if it found nothing to check. */
    @Test
    void theSweepActuallyFindsTheAdministrativeEndpoints() {
        assertThat(adminEndpoints()).hasSizeGreaterThan(10);
        assertThat(adminEndpoints())
                .contains("/api/{version}/admin/accounts/{accountId}/block")
                .contains("/api/{version}/admin/specializations")
                .anySatisfy(route -> assertThat(route).contains("/admin/exercises"));
    }

    private static TreeSet<String> adminEndpoints() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        TreeSet<String> routes = new TreeSet<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.fitness")) {
            Class<?> controller = load(definition.getBeanClassName());
            RequestMapping base = AnnotationUtils.findAnnotation(controller, RequestMapping.class);
            String prefix = base == null || base.value().length == 0 ? "" : base.value()[0];
            if (!prefix.contains("/admin")) {
                continue;
            }
            for (Method method : controller.getDeclaredMethods()) {
                if (isMutating(method)) {
                    routes.add(prefix + suffixOf(method));
                }
            }
        }
        return routes;
    }

    private static boolean isMutating(Method method) {
        return AnnotationUtils.findAnnotation(method, PostMapping.class) != null
                || AnnotationUtils.findAnnotation(method, PutMapping.class) != null
                || AnnotationUtils.findAnnotation(method, PatchMapping.class) != null
                || AnnotationUtils.findAnnotation(method, DeleteMapping.class) != null;
    }

    private static String suffixOf(Method method) {
        PostMapping post = AnnotationUtils.findAnnotation(method, PostMapping.class);
        if (post != null) {
            return first(post.path());
        }
        PutMapping put = AnnotationUtils.findAnnotation(method, PutMapping.class);
        if (put != null) {
            return first(put.path());
        }
        PatchMapping patch = AnnotationUtils.findAnnotation(method, PatchMapping.class);
        if (patch != null) {
            return first(patch.path());
        }
        DeleteMapping delete = AnnotationUtils.findAnnotation(method, DeleteMapping.class);
        return delete == null ? "" : first(delete.path());
    }

    private static String first(String[] paths) {
        return paths.length == 0 ? "" : paths[0];
    }

    /** Template variables stand in for whatever a real request carries. */
    private static String concreteFormOf(String route) {
        return Arrays.stream(route.split("/"))
                .map(segment -> segment.startsWith("{") ? "x" : segment)
                .reduce((left, right) -> left + "/" + right)
                .orElse(route);
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
