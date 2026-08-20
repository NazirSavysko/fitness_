package com.fitness.admin.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.admin.internal.service.AdminAccountCard;
import com.fitness.admin.internal.service.AdminAccountListItem;
import com.fitness.admin.internal.service.AdminAuditEntry;
import com.fitness.admin.internal.service.AdminMetrics;
import com.fitness.auth.api.AccountState;
import com.fitness.auth.api.ApplicationRole;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * docs/13 §13.2, checked against the <strong>actual serialised responses</strong> rather than
 * against intent.
 *
 * <p>An administrator must not read messages, watch videos, see personal exercises, or see fitness
 * data, programmes and workout history. The account card is where that gets violated by accident:
 * somebody adds "recent sessions" to it because it would be useful on the screen, and a count
 * becomes a list.
 */
class AdminExposureTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Words that have no business appearing anywhere in an administrative response. */
    private static final List<String> FORBIDDEN = List.of(
            "message", "body", "text", "video", "url", "link", "storagekey",
            "workoutsession", "session", "set", "exercisename", "plan", "programme", "program",
            "weight", "reps", "token", "passwordhash", "hash", "impersonat");

    @Test
    @DisplayName("The account card serialises counts and nothing that could hold content")
    void theAccountCardCarriesOnlyCounts() {
        AdminAccountCard card = new AdminAccountCard(
                UUID.randomUUID(),
                "ada@example.test",
                "Ада",
                true,
                Set.of(ApplicationRole.USER),
                AccountState.ACTIVE,
                null,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-08-01T00:00:00Z"),
                42L,
                2L,
                false);

        assertThat(keysOf(card)).containsExactlyInAnyOrder(
                "id", "email", "displayName", "emailVerified", "roles", "status", "blockedReason",
                "registeredAt", "lastLoginAt", "workoutCount", "clientCount", "hasTrainer");
    }

    @Test
    void noAdministrativeResponseRecordHasAFieldThatCouldHoldUserContent() {
        for (Class<?> type : List.of(
                AdminAccountCard.class,
                AdminAccountListItem.class,
                AdminAuditEntry.class,
                AdminMetrics.class)) {
            for (RecordComponent component : type.getRecordComponents()) {
                String name = component.getName().toLowerCase(Locale.ROOT);
                assertThat(FORBIDDEN.stream().filter(name::contains).toList())
                        .as("%s.%s", type.getSimpleName(), component.getName())
                        .isEmpty();
            }
        }
    }

    /**
     * The one an administrator would most like to have, and the one that destroys every guarantee
     * the rest of the system makes (docs/13 §13.2, docs/53 §2).
     */
    @Test
    void nothingInThisModuleActsOnSomebodyElsesBehalf() {
        for (Class<?> controller : adminControllers()) {
            for (Method method : controller.getDeclaredMethods()) {
                String name = method.getName().toLowerCase(Locale.ROOT);
                assertThat(name)
                        .as("%s#%s", controller.getSimpleName(), method.getName())
                        .doesNotContain("impersonat")
                        .doesNotContain("loginas")
                        .doesNotContain("assume")
                        .doesNotContain("switchuser");
                assertThat(method.getReturnType().getSimpleName().toLowerCase(Locale.ROOT))
                        .as("%s#%s returns", controller.getSimpleName(), method.getName())
                        .doesNotContain("token");
            }
        }
    }

    /** docs/13 §13.5, docs/53 §4: no endpoint grants {@code ADMIN}, not even to another one. */
    @Test
    void nothingGrantsTheAdministratorRole() {
        for (Class<?> controller : adminControllers()) {
            for (Method method : controller.getDeclaredMethods()) {
                assertThat(method.getName().toLowerCase(Locale.ROOT))
                        .as("%s#%s", controller.getSimpleName(), method.getName())
                        .doesNotContain("admin");
            }
        }
    }

    private static Set<String> keysOf(Object response) {
        return JSON.readValue(JSON.writeValueAsString(response), Map.class).keySet();
    }

    private static List<Class<?>> adminControllers() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        return scanner.findCandidateComponents("com.fitness.admin").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(AdminExposureTest::load)
                .toList();
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void thereAreExactlyTheThreeAdministrativeControllersThisModuleOwns() {
        assertThat(adminControllers())
                .extracting(Class::getSimpleName)
                .containsExactlyInAnyOrder(
                        "AdminAccountController", "AdminAuditLogController", "AdminMetricsController");
        assertThat(Arrays.stream(AdminAccountCard.class.getRecordComponents()).count()).isEqualTo(12);
    }
}
