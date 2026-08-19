package com.fitness.chat.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * docs/31 item 37 is a rule about the shape of the API, not about the behaviour of a service: there
 * must be no way to find a person and message them. A check inside a method can be forgotten, and
 * the first person to add a convenience endpoint that takes a recipient will not think of
 * themselves as removing a safety rule — they will think they are saving the client a round trip.
 *
 * <p>So the absences are asserted directly. Three of them: nothing accepts a recipient, nothing
 * creates a conversation, and nothing edits a message.
 */
class ChatApiShapeTest {

    private static final JavaClasses CHAT = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.fitness.chat");

    /**
     * A conversation exists for a real pair or it does not exist. No endpoint may take the other
     * person's identifier, because an endpoint that does is a messaging feature for strangers.
     */
    @Test
    void noEndpointAcceptsARecipient() {
        List<String> offenders = new ArrayList<>();
        for (Class<?> body : requestBodies()) {
            for (RecordComponent component : body.getRecordComponents()) {
                String name = component.getName().toLowerCase(Locale.ROOT);
                boolean namesAPerson = name.contains("recipient")
                        || name.contains("touser")
                        || name.contains("counterpart")
                        || name.equals("userid")
                        || name.equals("trainerid")
                        || name.equals("clientid")
                        || name.equals("trainceruserid")
                        || name.endsWith("useridtosend");
                if (namesAPerson) {
                    offenders.add(body.getSimpleName() + "." + component.getName());
                }
            }
        }

        assertThat(offenders)
                .as("""
                        docs/31 item 37: there is no way to find a person and write to them. \
                        A request body naming a person is that missing feature, delivered by \
                        accident. Address a conversation instead.\
                        """)
                .isEmpty();
    }

    /** No path variable names a user either — the same rule, one layer out. */
    @Test
    void noEndpointPathAddressesAUser() {
        List<String> offenders = handlers().stream()
                .map(ChatApiShapeTest::pathOf)
                .filter(path -> path.contains("{userId}")
                        || path.contains("{trainerId}")
                        || path.contains("{clientId}")
                        || path.contains("{recipientId}"))
                .toList();

        assertThat(offenders).isEmpty();
    }

    /**
     * docs/21 §21.4: conversations are opened by the event, not by a person wanting one. A
     * {@code POST /conversations} would let somebody conjure a pair that {@code coaching} never
     * agreed to.
     */
    @Test
    void thereIsNoEndpointThatCreatesAConversation() {
        List<String> creators = handlers().stream()
                .filter(method -> method.isAnnotatedWith(PostMapping.class))
                .map(ChatApiShapeTest::pathOf)
                .filter(path -> path.endsWith("/conversations"))
                .toList();

        assertThat(creators).isEmpty();
    }

    /**
     * docs/10 §10.2: messages cannot be edited. There is no "edit" check anywhere in the service
     * layer because there is nothing to check — the endpoint does not exist, and the body has no
     * setter.
     */
    @Test
    void thereIsNoEndpointThatEditsAMessage() {
        List<String> editors = handlers().stream()
                .filter(method -> method.isAnnotatedWith(PutMapping.class)
                        || method.isAnnotatedWith(PatchMapping.class))
                .map(ChatApiShapeTest::pathOf)
                .toList();

        assertThat(editors)
                .as("a message is written once; deleting your own leaves a tombstone")
                .isEmpty();
    }

    /** The one mutation a message allows, so the test above cannot pass by there being no endpoints. */
    @Test
    void deletingYourOwnMessageIsTheOnlyThingThatChangesOne() {
        List<String> deletes = handlers().stream()
                .filter(method -> method.isAnnotatedWith(DeleteMapping.class))
                .map(ChatApiShapeTest::pathOf)
                .toList();

        assertThat(deletes).contains("/api/{version}/messages/{messageId}");
    }

    private static List<JavaMethod> handlers() {
        List<JavaMethod> handlers = new ArrayList<>();
        for (JavaClass controller : CHAT) {
            if (!controller.isAnnotatedWith(RestController.class)) {
                continue;
            }
            controller.getMethods().stream()
                    .filter(ChatApiShapeTest::isHandler)
                    .forEach(handlers::add);
        }
        return handlers;
    }

    private static boolean isHandler(JavaMethod method) {
        return method.isAnnotatedWith(GetMapping.class)
                || method.isAnnotatedWith(PostMapping.class)
                || method.isAnnotatedWith(PutMapping.class)
                || method.isAnnotatedWith(PatchMapping.class)
                || method.isAnnotatedWith(DeleteMapping.class)
                || method.isAnnotatedWith(RequestMapping.class);
    }

    private static String pathOf(JavaMethod method) {
        JavaClass controller = method.getOwner();
        String base = controller.isAnnotatedWith(RequestMapping.class)
                ? first(controller.getAnnotationOfType(RequestMapping.class).value(),
                        controller.getAnnotationOfType(RequestMapping.class).path())
                : "";
        String suffix = mappingPath(method);
        if (suffix.isEmpty()) {
            return base;
        }
        return suffix.startsWith("/") ? base + suffix : base + "/" + suffix;
    }

    private static String mappingPath(JavaMethod method) {
        for (Class<? extends Annotation> mapping : List.of(
                GetMapping.class, PostMapping.class, PutMapping.class,
                PatchMapping.class, DeleteMapping.class, RequestMapping.class)) {
            if (!method.isAnnotatedWith(mapping)) {
                continue;
            }
            Annotation annotation = method.getAnnotationOfType(mapping);
            return switch (annotation) {
                case GetMapping get -> first(get.value(), get.path());
                case PostMapping post -> first(post.value(), post.path());
                case PutMapping put -> first(put.value(), put.path());
                case PatchMapping patch -> first(patch.value(), patch.path());
                case DeleteMapping delete -> first(delete.value(), delete.path());
                case RequestMapping request -> first(request.value(), request.path());
                default -> "";
            };
        }
        return "";
    }

    private static String first(String[] value, String[] path) {
        if (value.length > 0) {
            return value[0];
        }
        return path.length > 0 ? path[0] : "";
    }

    /** Every record nested in {@link ChatDtos}, which is where all request bodies live. */
    private static List<Class<?>> requestBodies() {
        List<Class<?>> bodies = Arrays.stream(ChatDtos.class.getDeclaredClasses())
                .filter(Class::isRecord)
                .toList();
        assertThat(bodies).as("the request bodies of the module").isNotEmpty();
        return bodies;
    }

    /** Guards the guard: the scan must actually be looking at identifier-shaped components. */
    @Test
    void theScanIsLookingAtRealRequestBodies() {
        boolean seesUuidComponents = requestBodies().stream()
                .flatMap(body -> Arrays.stream(body.getRecordComponents()))
                .anyMatch(component -> component.getType() == UUID.class
                        || component.getType() == List.class);

        assertThat(seesUuidComponents)
                .as("the request bodies do carry identifiers, so an absent recipient means something")
                .isTrue();
    }
}
