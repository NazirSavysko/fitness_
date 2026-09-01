package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.user.api.UserFacade;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The trainer's view of a client (docs/09 §9.4), end to end.
 *
 * <p>Worth a real database and a real dispatcher rather than mocks, because everything that can be
 * wrong here is <em>between</em> the pieces. The access check is an interceptor registered by
 * {@code coaching} in front of routes served by {@code user}, {@code plan} and {@code workout};
 * whether it actually runs is a question about Spring MVC's handler chain, not about any class in
 * isolation. And the failure mode is the worst one this application has: somebody's training diary,
 * their weight, their programme, handed to a stranger — silently, with a 200.
 *
 * <p>docs/49 §7 lists what has to hold. The items about the session view and about who may edit a
 * programme are covered where that behaviour lives; what is pinned here is the guard, what the
 * client card exposes, and the shape of the bulk call.
 *
 * <p>Requires Docker; skipped without it.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("What a trainer may see of a client")
class TrainerClientViewsIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    /** Every route that serves one person's data on another person's request. */
    private static final String PROFILE = "/api/v1/clients/%s/profile";
    private static final String PLAN = "/api/v1/clients/%s/plan";
    private static final String WEEKS = "/api/v1/clients/%s/weeks";
    private static final String WORKOUTS = "/api/v1/clients/%s/workouts";

    @MockitoBean
    CurrentUserProvider currentUsers;
    @MockitoSpyBean
    UserFacade users;

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SessionFactory sessionFactory;

    private UUID trainer;
    private UUID client;
    private UUID stranger;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM workout_data.workout_session");
        jdbc.update("DELETE FROM plan_data.training_plan");
        jdbc.update("DELETE FROM coaching_data.coaching_relation");
        jdbc.update("DELETE FROM user_data.user_weight_measurement");
        jdbc.update("DELETE FROM user_data.user_profile");

        trainer = seedProfile("Olena", "Tkachenko");
        client = seedProfile("Petro", "Bondarenko");
        stranger = seedProfile("Iryna", "Melnyk");
        actAs(trainer, ApplicationRole.TRAINER);
    }

    @Nested
    @DisplayName("The guard in front of every route naming a client")
    class TheGuard {

        /** docs/49 §7 items 1 and 2. */
        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {PROFILE, PLAN, WEEKS, WORKOUTS})
        void refusesSomebodyWhoIsNotThisPersonsTrainer(String route) throws Exception {
            relate(trainer, client, "ACTIVE");

            actAs(stranger, ApplicationRole.TRAINER);

            mvc.perform(get(route.formatted(client)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CLIENT_NOT_VISIBLE"));
        }

        /**
         * docs/49 §7 item 2, stated on its own because it is the part people get wrong. A 403 would
         * confirm that the identifier belongs to a real person, and a trainer walking identifiers
         * must learn nothing at all — including whether the account exists.
         */
        @Test
        void answersTheSameWhetherTheClientExistsOrNot() throws Exception {
            String forAStranger = body(get(PROFILE.formatted(stranger)));
            String forNobody = body(get(PROFILE.formatted(UUID.randomUUID())));

            assertThat(withoutInstance(forAStranger)).isEqualTo(withoutInstance(forNobody));
        }

        /**
         * docs/49 §7 item 4: one test per endpoint, because one of them will be the one forgotten.
         *
         * <p>The collaboration is ended through the endpoint that ends collaborations, not with an
         * {@code UPDATE}. That matters: the answer is cached for sixty seconds, so the route that
         * answered 200 a moment ago will keep answering 200 unless the transition evicts the entry
         * after it commits. Ending it in the database would test the query and quietly skip the
         * part of this that has actually gone wrong in real systems.
         */
        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {PROFILE, PLAN, WEEKS, WORKOUTS})
        void closesEveryRouteWhenTheCollaborationEnds(String route) throws Exception {
            UUID relation = relate(trainer, client, "ACTIVE");
            mvc.perform(get(route.formatted(client))).andExpect(status().isOk());

            mvc.perform(post("/api/v1/coaching/" + relation + "/end"))
                    .andExpect(status().isOk());

            mvc.perform(get(route.formatted(client))).andExpect(status().isNotFound());
        }

        /** docs/49 §7 item 5: suspension is not access. */
        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {PROFILE, PLAN, WEEKS, WORKOUTS})
        void closesEveryRouteWhileTheCollaborationIsSuspended(String route) throws Exception {
            relate(trainer, client, "SUSPENDED");

            mvc.perform(get(route.formatted(client))).andExpect(status().isNotFound());
        }

        /** A trainer is not their own client, whatever the database says. */
        @Test
        void doesNotLetSomebodyReachTheirOwnDataThroughTheClientRoutes() throws Exception {
            mvc.perform(get(PROFILE.formatted(trainer))).andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("The client card")
    class TheClientCard {

        @BeforeEach
        void becomeTheirTrainer() {
            relate(trainer, client, "ACTIVE");
        }

        /**
         * docs/49 §7 item 12, and the reason {@code ClientProfileView} is its own record rather than
         * the owner's with fields blanked: a record with nowhere to put an email address cannot leak
         * one when somebody adds a field to the profile screen next year.
         */
        @Test
        void carriesNoEmailAddressAndNoSettings() throws Exception {
            String card = body(get(PROFILE.formatted(client)));

            assertThat(card).doesNotContainIgnoringCase("email")
                    .doesNotContainIgnoringCase("birthdate")
                    .doesNotContainIgnoringCase("settings")
                    .doesNotContainIgnoringCase("timezone")
                    .doesNotContainIgnoringCase("address");
        }

        @Test
        void showsAgeAndTheWeightTrendRatherThanTheMeasurements() throws Exception {
            jdbc.update("UPDATE user_data.user_profile SET birth_date = ?, height_cm = 180 WHERE id = ?",
                    java.sql.Date.valueOf(LocalDate.now().minusYears(30).minusDays(1)), client);
            weighIn(client, "82.0", Instant.now().minus(30, ChronoUnit.DAYS));
            weighIn(client, "80.5", Instant.now());

            mvc.perform(get(PROFILE.formatted(client)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.age").value(30))
                    .andExpect(jsonPath("$.currentWeightKg").value(80.5))
                    .andExpect(jsonPath("$.weightTrendKg").value(-1.5))
                    .andExpect(jsonPath("$.displayName").value("Petro Bondarenko"));
        }

        /** docs/49 §7 item 10: the trainer reads exactly the weeks the client reads. */
        @Test
        void showsTheSameWeeksTheClientSeesForThemselves() throws Exception {
            trained(client, LocalDate.now().minusDays(3), "Europe/Kyiv", "1200.00");
            trained(client, LocalDate.now().minusDays(10), "Europe/Kyiv", "900.00");

            String throughTheTrainer = body(get(WEEKS.formatted(client)));
            actAs(client, ApplicationRole.USER);
            String throughTheClient = body(get("/api/v1/me/stats/weeks"));

            assertThat(throughTheTrainer).isEqualTo(throughTheClient);
        }

        /**
         * docs/49 §7 item 11. A session started at 23:50 on a Sunday in Kyiv had, for the person
         * doing it, that Sunday's date — and Sunday closes an ISO week. Grouped in UTC it would be
         * 20:50 on the same Sunday and land in the same week by luck; the case that matters is the
         * one where the trainer is in UTC and the client is not, and the answer must still be the
         * client's week. It is, because the date was fixed at ingestion and is stored.
         */
        @Test
        void countsWeeksInTheClientsOwnReckoningNotTheTrainers() throws Exception {
            LocalDate sunday = LocalDate.now().with(java.time.DayOfWeek.SUNDAY).minusWeeks(1);
            trained(client, sunday, "Europe/Kyiv", "1000.00");

            mvc.perform(get(WEEKS.formatted(client))
                            .param("from", sunday.minusDays(14).toString())
                            .param("to", sunday.plusDays(14).toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].weekStart")
                            .value(sunday.minusDays(6).toString()))
                    .andExpect(jsonPath("$[0].sessions").value(1));
        }

        @Test
        void listsTheSessionsOfOneWeek() throws Exception {
            LocalDate day = LocalDate.now().minusDays(2);
            trained(client, day, "UTC", "1500.00");
            trained(client, day.minusDays(21), "UTC", "700.00");

            mvc.perform(get(WORKOUTS.formatted(client))
                            .param("weekStart", day.with(java.time.DayOfWeek.MONDAY).toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }
    }

    @Nested
    @DisplayName("The client list and its activity")
    class TheList {

        /** docs/49 §7 item 6: names for a page of clients arrive in one call, not one per row. */
        @Test
        void asksTheUserModuleOnceForAWholePageOfClients() throws Exception {
            for (int index = 0; index < 12; index++) {
                relate(trainer, seedProfile("Client", "Number" + index), "ACTIVE");
            }
            clearInvocations(users);

            mvc.perform(get("/api/v1/trainer/clients"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(12));

            verify(users, times(1)).findUsers(anySet());
        }

        /**
         * docs/49 §7 item 7, stated as the property that actually matters: <strong>fifty clients
         * cost what one client costs.</strong>
         *
         * <p>The endpoint itself is two statements and neither grows with the list — one asks which
         * of these people the caller may see, one reads their activity. The request costs five,
         * because {@code UserProvisioningInterceptor} spends three on every authenticated call
         * whatever it is for; that is the same three for one client as for fifty, which is why the
         * comparison is the assertion that matters and the absolute number is only a guard against
         * the constant part quietly growing.
         *
         * <p>This is the test that found the fan-out. The access check was written as a predicate
         * called once per identifier, which reads perfectly and is one statement per client on a
         * cold cache; nothing but a query count says so.
         */
        @Test
        void costsTheSameForFiftyClientsAsForOne() throws Exception {
            List<UUID> clients = new java.util.ArrayList<>();
            for (int index = 0; index < 50; index++) {
                UUID each = seedProfile("Client", "Fifty" + index);
                relate(trainer, each, "ACTIVE");
                trained(each, LocalDate.now().minusDays(1), "UTC", "100.00");
                clients.add(each);
            }

            long forOne = countingQueries(() -> activityOf(clients.subList(0, 1), 1));
            long forFifty = countingQueries(() -> activityOf(clients, 50));

            assertThat(forFifty)
                    .as("""
                            The activity endpoint fans out: it costs %d statements for fifty \
                            clients and %d for one. A trainer opens this screen every time they \
                            use the application, and the access question is the part that will \
                            quietly become per-client — ask it in bulk.

                            What it ran:
                            %s""".formatted(forFifty, forOne, lastStatements))
                    .isEqualTo(forOne)
                    .isLessThanOrEqualTo(5);
        }

        private void activityOf(List<UUID> clients, int expected) throws Exception {
            mvc.perform(post("/api/v1/trainer/clients/activity")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(idsAsJson(clients)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(expected));
        }

        /**
         * docs/49 §7 item 8. Silently, and that word is the requirement: an error naming the
         * identifiers a caller may not see tells them which identifiers exist.
         */
        @Test
        void dropsClientsTheCallerMayNotSeeWithoutSayingSo() throws Exception {
            relate(trainer, client, "ACTIVE");
            UUID somebodyElsesClient = seedProfile("Not", "Yours");

            String answer = body(post("/api/v1/trainer/clients/activity")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(idsAsJson(List.of(client, somebodyElsesClient, stranger))));

            assertThat(answer)
                    .contains(client.toString())
                    .doesNotContain(somebodyElsesClient.toString())
                    .doesNotContain(stranger.toString());
        }

        /** docs/49 §7 item 9: a bulk endpoint is not an export. */
        @Test
        void refusesMoreThanTwoHundredIdentifiers() throws Exception {
            List<UUID> tooMany = new java.util.ArrayList<>();
            for (int index = 0; index <= 200; index++) {
                tooMany.add(UUID.randomUUID());
            }

            mvc.perform(post("/api/v1/trainer/clients/activity")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(idsAsJson(tooMany)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void refusesAnEmptyList() throws Exception {
            mvc.perform(post("/api/v1/trainer/clients/activity")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"clientIds\":[]}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void reportsSessionsAndTonnageOfTheLastSevenDaysAndTheLastWorkoutWheneverItWas() throws Exception {
            relate(trainer, client, "ACTIVE");
            trained(client, LocalDate.now().minusDays(2), "UTC", "1200.00");
            trained(client, LocalDate.now().minusDays(40), "UTC", "800.00");

            mvc.perform(post("/api/v1/trainer/clients/activity")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(idsAsJson(List.of(client))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].sessionsLast7Days").value(1))
                    .andExpect(jsonPath("$[0].tonnageLast7DaysKg").value(1200.00))
                    .andExpect(jsonPath("$[0].lastWorkoutAt").isNotEmpty());
        }
    }

    // ---------------------------------------------------------------- fixtures

    private void actAs(UUID userId, ApplicationRole role) {
        CurrentUser user = new CurrentUser(
                userId, userId + "@fitness.test", true, EnumSet.of(ApplicationRole.USER, role));
        Mockito.when(currentUsers.requireCurrentUser()).thenReturn(user);
        Mockito.when(currentUsers.currentUser()).thenReturn(Optional.of(user));
    }

    private UUID seedProfile(String firstName, String lastName) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO user_data.user_profile
                    (id, first_name, last_name, gender, created_at, updated_at)
                VALUES (?, ?, ?, 'UNSPECIFIED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, firstName, lastName);
        return id;
    }

    private void weighIn(UUID userId, String weightKg, Instant measuredAt) {
        jdbc.update("""
                INSERT INTO user_data.user_weight_measurement
                    (id, user_id, weight_kg, measured_at, created_at)
                VALUES (?, ?, CAST(? AS NUMERIC), ?, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), userId, weightKg, java.sql.Timestamp.from(measuredAt));
    }

    private UUID relate(UUID trainerId, UUID clientId, String status) {
        UUID relationId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO coaching_data.coaching_relation
                    (id, trainer_user_id, client_user_id, status, requested_by,
                     created_at, started_at, updated_at)
                VALUES (?, ?, ?, ?, 'CLIENT',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, relationId, trainerId, clientId, status);
        jdbc.update("""
                INSERT INTO plan_data.training_plan
                    (id, owner_user_id, author_user_id, name, kind, status, created_at, updated_at)
                VALUES (?, ?, ?, 'Programme', 'PERSONAL', 'ACTIVE',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT DO NOTHING
                """, UUID.randomUUID(), clientId, trainerId);
        return relationId;
    }

    private void trained(UUID userId, LocalDate on, String timezone, String tonnageKg) {
        Instant startedAt = on.atTime(23, 50).atZone(java.time.ZoneId.of(timezone)).toInstant();
        jdbc.update("""
                INSERT INTO workout_data.workout_session
                    (id, user_id, day_name, status, started_at, finished_at, user_timezone,
                     workout_date, total_tonnage_kg, total_reps, total_sets,
                     created_at, updated_at)
                VALUES (?, ?, 'Day', 'COMPLETED', ?, ?, ?, ?, CAST(? AS NUMERIC), 40, 12,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """,
                UUID.randomUUID(), userId,
                java.sql.Timestamp.from(startedAt),
                java.sql.Timestamp.from(startedAt.plus(1, ChronoUnit.HOURS)),
                timezone, java.sql.Date.valueOf(on), tonnageKg);
    }

    private static String idsAsJson(List<UUID> ids) {
        return ids.stream()
                .map(id -> "\"" + id + "\"")
                .collect(java.util.stream.Collectors.joining(",", "{\"clientIds\":[", "]}"));
    }

    private String body(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse().getContentAsString();
    }

    /** The {@code instance} of a problem document is the request URI and differs by construction. */
    private static String withoutInstance(String problem) {
        return problem.replaceAll("\"instance\":\"[^\"]*\"", "")
                .replaceAll("\"requestId\":\"[^\"]*\"", "");
    }

    /** How many statements one call sends. Hibernate counts them; nothing has to be guessed. */
    private long countingQueries(ThrowingRunnable call) throws Exception {
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();
        long before = statistics.getPrepareStatementCount();
        call.run();
        lastStatements = String.join("\n", statistics.getQueries());
        return statistics.getPrepareStatementCount() - before;
    }

    private String lastStatements = "";

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
