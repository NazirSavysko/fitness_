package com.fitness.coaching.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The test docs/49 §2 calls the deliverable that matters most: <strong>no endpoint serving one
 * person's data to another can skip the access check.</strong>
 *
 * <p>There are six such endpoints across three modules, and none of those modules may call
 * {@code coaching} at the web layer — {@code user} sits at level 2 and {@code coaching} at level 3.
 * So the check is not repeated per module; it is an interceptor registered by the module that owns
 * the answer, in front of every route naming a {@code clientId}.
 *
 * <p>Which means the thing that can go wrong is not a forgotten call but a <em>path that does not
 * match the pattern</em> — an endpoint mounted at {@code /api/v1/trainer/{clientId}/…} would take a
 * client identifier and never be guarded. That is what this test looks for, and it is why it scans
 * the whole application rather than one module.
 */
class ClientAccessRoutesTest {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    @Test
    @DisplayName("Every route naming a client falls under the guard's pattern")
    void noClientRouteEscapesTheInterceptor() {
        List<String> unguarded = clientRoutes().stream()
                .filter(route -> !MATCHER.match(CoachingWebConfiguration.CLIENT_ROUTES, concrete(route)))
                .toList();

        assertThat(unguarded)
                .as("""
                        An endpoint takes a clientId on a path the access interceptor does not cover,
                        so one person's training data would be served to another without the question
                        being asked. Either mount it under /api/{version}/clients/{clientId}/… or
                        widen the pattern in CoachingWebConfiguration — deliberately.""")
                .isEmpty();
    }

    /** A sweep that found nothing would pass for the wrong reason. */
    @Test
    void theSweepFindsTheClientEndpointsThatExist() {
        assertThat(clientRoutes())
                .contains(
                        "/api/{version}/clients/{clientId}/profile",
                        "/api/{version}/clients/{clientId}/plan",
                        "/api/{version}/clients/{clientId}/weeks",
                        "/api/{version}/clients/{clientId}/workouts");
    }

    /**
     * An endpoint that takes client identifiers in its body cannot be guarded by an interceptor —
     * the identifiers are not in the path, so no URL pattern reaches them. Every such endpoint has
     * to ask the question itself, and this pins the list of them.
     *
     * <p>Three exist, and each is in that position for its own reason:
     *
     * <ul>
     *   <li>{@code POST /coaching/invitations} names a person who is <em>not</em> a client yet —
     *       that is the point of an invitation. It reads none of their data; it writes a pending
     *       relation, which {@code CoachingService} refuses if one already exists.
     *   <li>{@code POST /plan-templates/{templateId}/apply} writes a plan onto a client, and
     *       {@code PlanTemplateService.apply} asks {@code CoachingPort.isActiveTrainerOf} before
     *       copying anything.
     *   <li>{@code POST /trainer/clients/activity} reads the data of many clients at once, so it
     *       takes a list rather than a path segment. It passes {@code CoachingPort::isActiveTrainerOf}
     *       into {@link com.fitness.workout.internal.service.ClientActivityService} and drops every
     *       identifier that answers no.
     * </ul>
     *
     * <p>A fourth entry appearing here is an endpoint touching one person's data on another
     * person's request with nothing in front of it. Add it only alongside the check.
     */
    @Test
    void everyEndpointTakingClientIdsOutsideThePathIsAccountedFor() {
        assertThat(routesTakingClientIdsInTheBody())
                .as("""
                        A request body carries client identifiers on a route no interceptor can \
                        guard. Confirm the handler asks the access question per identifier, then \
                        list it here with the reason.""")
                .containsExactly(
                        "/api/{version}/coaching/invitations",
                        "/api/{version}/plan-templates/{templateId}/apply",
                        "/api/{version}/trainer/clients/activity");
    }

    private static TreeSet<String> clientRoutes() {
        TreeSet<String> routes = new TreeSet<>();
        forEachHandler((controller, method, route) -> {
            if (route.contains("{clientId}")) {
                routes.add(route);
            }
        });
        return routes;
    }

    private static TreeSet<String> routesTakingClientIdsInTheBody() {
        TreeSet<String> routes = new TreeSet<>();
        forEachHandler((controller, method, route) -> {
            if (Arrays.stream(method.getParameters()).anyMatch(ClientAccessRoutesTest::carriesClientIds)) {
                routes.add(route);
            }
        });
        return routes;
    }

    /**
     * A body carries client identifiers when it is a record with a component named for a client and
     * typed as an identifier — a {@link UUID} or a list of them. Matching on the type’s own name
     * would miss a body that names its field {@code clientIds} inside a {@code BulkRequest}, which
     * is exactly the case worth catching.
     */
    private static boolean carriesClientIds(Parameter parameter) {
        if (parameter.getAnnotation(RequestBody.class) == null || !parameter.getType().isRecord()) {
            return false;
        }
        return Arrays.stream(parameter.getType().getRecordComponents())
                .anyMatch(component -> component.getName().toLowerCase().contains("client")
                        && (component.getType() == UUID.class
                                || Collection.class.isAssignableFrom(component.getType())));
    }

    private interface HandlerVisitor {
        void visit(Class<?> controller, Method method, String route);
    }

    private static void forEachHandler(HandlerVisitor visitor) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        for (BeanDefinition definition : scanner.findCandidateComponents("com.fitness")) {
            Class<?> controller = load(definition.getBeanClassName());
            RequestMapping base = AnnotationUtils.findAnnotation(controller, RequestMapping.class);
            String prefix = base == null || base.value().length == 0 ? "" : base.value()[0];
            for (Method method : controller.getDeclaredMethods()) {
                String suffix = suffixOf(method);
                if (suffix != null) {
                    visitor.visit(controller, method, prefix + suffix);
                }
            }
        }
    }

    private static @org.jspecify.annotations.Nullable String suffixOf(Method method) {
        GetMapping get = AnnotationUtils.findAnnotation(method, GetMapping.class);
        if (get != null) {
            return first(get.path());
        }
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
        return delete == null ? null : first(delete.path());
    }

    private static String first(String[] paths) {
        return paths.length == 0 ? "" : paths[0];
    }

    private static String concrete(String route) {
        List<String> segments = new ArrayList<>();
        for (String segment : route.split("/")) {
            segments.add(segment.startsWith("{") ? "x" : segment);
        }
        return String.join("/", segments);
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
